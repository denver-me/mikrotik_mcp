package com.mikrotikmcp.router.execution;

import com.mikrotikmcp.router.model.RouterTransportType;

import java.util.List;

public record RouterExecutionResult(
        boolean success,
        String summary,
        List<String> responses,
        RouterTransportType transportUsed,
        boolean fallbackUsed,
        List<RouterExecutionAttempt> attempts
) {
    public RouterExecutionResult {
        responses = responses == null ? List.of() : List.copyOf(responses);
        attempts = attempts == null ? List.of() : List.copyOf(attempts);
    }

    public String asText() {
        StringBuilder text = new StringBuilder("success=").append(success)
                .append("\ntransportUsed=")
                .append(transportUsed == null ? "none" : transportUsed.name().toLowerCase())
                .append("\nfallbackUsed=").append(fallbackUsed);
        if (!attempts.isEmpty()) {
            text.append("\nattempts:");
            attempts.forEach(attempt -> text.append("\n- ").append(attempt.asText()));
        }
        text.append("\n").append(summary);
        if (!responses.isEmpty()) text.append("\nresponses:\n").append(String.join("\n", responses));
        return text.toString();
    }
}
