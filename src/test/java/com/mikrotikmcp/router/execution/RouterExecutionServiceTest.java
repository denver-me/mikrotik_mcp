package com.mikrotikmcp.router.execution;

import com.mikrotikmcp.credentials.CredentialRecord;
import com.mikrotikmcp.router.command.RouterCommandCompiler;
import com.mikrotikmcp.router.model.RouterTransportType;
import com.mikrotikmcp.router.model.SurfaceCommand;
import com.mikrotikmcp.router.transport.RouterTransport;
import com.mikrotikmcp.router.transport.TransportExecutionResult;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouterExecutionServiceTest {
    @Test
    void readOnlyCommandFallsBackInInternalOrder() throws Exception {
        AtomicInteger apiCalls = new AtomicInteger();
        AtomicInteger restCalls = new AtomicInteger();
        AtomicInteger sshCalls = new AtomicInteger();
        RouterExecutionService service = service(passwordProfile(), Map.of(
                RouterTransportType.API, failing(apiCalls, "API unavailable"),
                RouterTransportType.REST, successful(restCalls, "REST data"),
                RouterTransportType.SSH, successful(sshCalls, "SSH data")));

        RouterExecutionResult result = service.execute("router", command("system.identity"));

        assertTrue(result.success());
        assertEquals(RouterTransportType.REST, result.transportUsed());
        assertTrue(result.fallbackUsed());
        assertEquals(List.of(RouterTransportType.API, RouterTransportType.REST),
                result.attempts().stream().map(RouterExecutionAttempt::transport).toList());
        assertEquals(1, apiCalls.get());
        assertEquals(1, restCalls.get());
        assertEquals(0, sshCalls.get());
    }

    @Test
    void mutatingCommandIsNeverRetried() throws Exception {
        AtomicInteger apiCalls = new AtomicInteger();
        AtomicInteger restCalls = new AtomicInteger();
        RouterExecutionService service = service(passwordProfile(), Map.of(
                RouterTransportType.API, failing(apiCalls, "connection reset"),
                RouterTransportType.REST, successful(restCalls, "must not run"),
                RouterTransportType.SSH, successful(new AtomicInteger(), "must not run")));

        RouterExecutionResult result = service.execute("router", command("system.reboot"));

        assertFalse(result.success());
        assertEquals(RouterTransportType.API, result.transportUsed());
        assertFalse(result.fallbackUsed());
        assertEquals(1, result.attempts().size());
        assertEquals(1, apiCalls.get());
        assertEquals(0, restCalls.get());
        assertTrue(result.summary().contains("not retried"));
    }

    @Test
    void transportsWithoutApplicableCredentialsAreSkipped() throws Exception {
        AtomicInteger apiCalls = new AtomicInteger();
        AtomicInteger restCalls = new AtomicInteger();
        AtomicInteger sshCalls = new AtomicInteger();
        CredentialRecord keyOnly = new CredentialRecord(null, "router", "192.0.2.1", "admin", "SSH_KEY",
                "", "key.pem", "", true, true, 8728, false, true, 80, false, true, 22);
        RouterExecutionService service = service(keyOnly, Map.of(
                RouterTransportType.API, successful(apiCalls, "must not run"),
                RouterTransportType.REST, successful(restCalls, "must not run"),
                RouterTransportType.SSH, successful(sshCalls, "SSH data")));

        RouterExecutionResult result = service.execute("router", command("system.identity"));

        assertTrue(result.success());
        assertEquals(RouterTransportType.SSH, result.transportUsed());
        assertEquals(0, apiCalls.get());
        assertEquals(0, restCalls.get());
        assertEquals(1, sshCalls.get());
    }

    private static RouterExecutionService service(
            CredentialRecord profile,
            Map<RouterTransportType, RouterTransport> transports
    ) {
        return new RouterExecutionService(new RouterCommandCompiler(), transports,
                name -> name.equals(profile.name()) ? profile : null);
    }

    private static RouterTransport failing(AtomicInteger calls, String message) {
        return (profile, command) -> {
            calls.incrementAndGet();
            throw new IOException(message);
        };
    }

    private static RouterTransport successful(AtomicInteger calls, String response) {
        return (profile, command) -> {
            calls.incrementAndGet();
            return new TransportExecutionResult(true, "ok", List.of(response));
        };
    }

    private static SurfaceCommand command(String operation) {
        return new SurfaceCommand(operation, Map.of());
    }

    private static CredentialRecord passwordProfile() {
        return new CredentialRecord(null, "router", "192.0.2.1", "admin", "PASSWORD", "secret", "", "", true,
                true, 8728, false, true, 80, false, true, 22);
    }
}
