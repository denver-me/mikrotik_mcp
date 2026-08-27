package com.mikrotikmcp.router.execution;

import com.mikrotikmcp.router.model.RouterTransportType;

/** Sanitized routing-attempt metadata returned to the MCP client. */
public record RouterExecutionAttempt(
        RouterTransportType transport,
        String outcome,
        long durationMs,
        String detail
) {
    public RouterExecutionAttempt {
        detail = detail == null ? "" : detail.replace('\n', ' ').replace('\r', ' ');
        if (detail.length() > 300) detail = detail.substring(0, 300);
    }

    public String asText() {
        return transport.name().toLowerCase() + " outcome=" + outcome
                + " durationMs=" + durationMs + (detail.isBlank() ? "" : " detail=" + detail);
    }
}
