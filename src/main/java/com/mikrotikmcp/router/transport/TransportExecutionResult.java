package com.mikrotikmcp.router.transport;

import java.util.List;

/** Raw result from one concrete transport attempt, before routing metadata is added. */
public record TransportExecutionResult(boolean success, String summary, List<String> responses) {
    public TransportExecutionResult {
        responses = responses == null ? List.of() : List.copyOf(responses);
    }
}
