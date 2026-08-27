package com.mikrotikmcp.router.execution;

import com.mikrotikmcp.credentials.CredentialDatabase;
import com.mikrotikmcp.credentials.CredentialRecord;
import com.mikrotikmcp.logging.McpLogging;
import com.mikrotikmcp.router.catalog.CommandDefinition;
import com.mikrotikmcp.router.catalog.SurfaceCommandDictionary;
import com.mikrotikmcp.router.command.RouterCommandCompiler;
import com.mikrotikmcp.router.model.CompiledRouterCommand;
import com.mikrotikmcp.router.model.RouterTransportType;
import com.mikrotikmcp.router.model.SurfaceCommand;
import com.mikrotikmcp.router.transport.ApiRouterTransport;
import com.mikrotikmcp.router.transport.RestRouterTransport;
import com.mikrotikmcp.router.transport.RouterTransport;
import com.mikrotikmcp.router.transport.SshRouterTransport;
import com.mikrotikmcp.router.transport.TransportExecutionResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/** Selects transports internally and retries only read-only commands. */
public final class RouterExecutionService {
    private static final Logger LOG = Logger.getLogger(RouterExecutionService.class.getName());
    private static final List<RouterTransportType> DEFAULT_TRANSPORT_ORDER = List.of(
            RouterTransportType.API, RouterTransportType.REST, RouterTransportType.SSH);

    private final RouterCommandCompiler compiler;
    private final Map<RouterTransportType, RouterTransport> transports;
    private final ProfileProvider profiles;

    public RouterExecutionService() {
        this(new RouterCommandCompiler(), Map.of(
                RouterTransportType.SSH, new SshRouterTransport(),
                RouterTransportType.API, new ApiRouterTransport(),
                RouterTransportType.REST, new RestRouterTransport()), RouterExecutionService::loadProfile);
    }

    RouterExecutionService(
            RouterCommandCompiler compiler,
            Map<RouterTransportType, RouterTransport> transports,
            ProfileProvider profiles
    ) {
        this.compiler = compiler;
        this.transports = Map.copyOf(transports);
        this.profiles = profiles;
    }

    public RouterExecutionResult execute(String profileName, SurfaceCommand surface) throws Exception {
        McpLogging.initialize();
        CredentialRecord profile = profiles.find(profileName);
        if (profile == null) throw new IllegalArgumentException("Unknown router profile: " + profileName);

        CommandDefinition definition = SurfaceCommandDictionary.require(surface.operation());
        List<RouterTransportType> candidates = candidates(profile, definition);
        if (candidates.isEmpty()) {
            throw new IllegalArgumentException("No eligible transport is configured for profile " + profileName
                    + " and operation " + surface.operation());
        }

        boolean mayFallback = !definition.mutating();
        List<RouterExecutionAttempt> attempts = new ArrayList<>();
        LOG.info(() -> "router_exec start profile=" + profileName + " operation=" + surface.operation()
                + " mutating=" + definition.mutating() + " routing=automatic");

        for (RouterTransportType type : candidates) {
            long started = System.nanoTime();
            try {
                CompiledRouterCommand compiled = compiler.compile(surface, type);
                TransportExecutionResult result = transports.get(type).execute(profile, compiled);
                long duration = elapsedMs(started);
                attempts.add(new RouterExecutionAttempt(type, result.success() ? "success" : "failed",
                        duration, result.summary()));
                if (result.success() || !mayFallback) {
                    logCompletion(profileName, surface.operation(), type, result.success(), attempts.size(), duration);
                    return new RouterExecutionResult(result.success(), result.summary(), result.responses(), type,
                            attempts.size() > 1, attempts);
                }
            }
            catch (Exception exception) {
                long duration = elapsedMs(started);
                attempts.add(new RouterExecutionAttempt(type, "error", duration,
                        exception.getClass().getSimpleName() + ": " + exception.getMessage()));
                LOG.warning(() -> "router_exec attempt failed profile=" + profileName + " transport=" + type
                        + " operation=" + surface.operation() + " durationMs=" + duration
                        + " error=" + exception.getMessage());
                if (!mayFallback) {
                    return failure("Mutating command was attempted once and was not retried", type, attempts);
                }
            }
        }

        RouterTransportType last = attempts.isEmpty() ? null : attempts.get(attempts.size() - 1).transport();
        LOG.warning(() -> "router_exec exhausted automatic transports profile=" + profileName
                + " operation=" + surface.operation() + " attempts=" + attempts.size());
        return failure("All eligible transports failed", last, attempts);
    }

    private static List<RouterTransportType> candidates(
            CredentialRecord profile,
            CommandDefinition definition
    ) {
        return DEFAULT_TRANSPORT_ORDER.stream()
                .filter(definition.transports()::contains)
                .filter(type -> eligible(profile, type))
                .toList();
    }

    private static boolean eligible(CredentialRecord profile, RouterTransportType type) {
        return switch (type) {
            case API -> profile.apiEnabled() && profile.hasPassword();
            case REST -> profile.restEnabled() && profile.hasPassword();
            case SSH -> profile.sshEnabled() && profile.hasUsableSshAuthentication();
        };
    }

    private static RouterExecutionResult failure(
            String summary,
            RouterTransportType used,
            List<RouterExecutionAttempt> attempts
    ) {
        return new RouterExecutionResult(false, summary, List.of(), used,
                attempts.size() > 1, attempts);
    }

    private static CredentialRecord loadProfile(String name) throws Exception {
        try (CredentialDatabase database = CredentialDatabase.openDefault()) {
            return database.findByName(name);
        }
    }

    private static long elapsedMs(long started) {
        return (System.nanoTime() - started) / 1_000_000;
    }

    private static void logCompletion(
            String profile,
            String operation,
            RouterTransportType transport,
            boolean success,
            int attempts,
            long duration
    ) {
        LOG.info(() -> "router_exec complete profile=" + profile + " operation=" + operation
                + " transport=" + transport + " success=" + success + " attempts=" + attempts
                + " durationMs=" + duration);
    }

    @FunctionalInterface
    interface ProfileProvider {
        CredentialRecord find(String name) throws Exception;
    }
}
