package com.mikrotikmcp.router;

import com.mikrotikmcp.credentials.CredentialDatabase;
import com.mikrotikmcp.credentials.CredentialRecord;
import com.mikrotikmcp.logging.McpLogging;

import java.util.Map;
import java.util.logging.Logger;

public final class RouterExecutionService {
    private static final Logger LOG = Logger.getLogger(RouterExecutionService.class.getName());
    private final RouterCommandCompiler compiler = new RouterCommandCompiler();
    private final Map<RouterTransportType, RouterTransport> transports = Map.of(
            RouterTransportType.SSH, new SshRouterTransport(),
            RouterTransportType.API, new ApiRouterTransport(),
            RouterTransportType.REST, new RestRouterTransport());

    public RouterExecutionResult execute(String profileName, SurfaceCommand surface, RouterTransportType type)
            throws Exception {
        McpLogging.initialize();
        long started = System.nanoTime();
        LOG.info(() -> "router_exec start profile=" + profileName + " transport=" + type
                + " operation=" + surface.operation());
        try (CredentialDatabase database = CredentialDatabase.openDefault()) {
            CredentialRecord profile = database.findByName(profileName);
            if (profile == null) throw new IllegalArgumentException("Unknown router profile: " + profileName);
            CompiledRouterCommand compiled = compiler.compile(surface, type);
            RouterExecutionResult result = transports.get(type).execute(profile, compiled);
            LOG.info(() -> "router_exec complete profile=" + profileName + " success=" + result.success()
                    + " durationMs=" + ((System.nanoTime() - started) / 1_000_000));
            return result;
        }
        catch (Exception exception) {
            LOG.warning(() -> "router_exec failed profile=" + profileName + " transport=" + type
                    + " operation=" + surface.operation() + " error=" + exception.getMessage());
            throw exception;
        }
    }
}
