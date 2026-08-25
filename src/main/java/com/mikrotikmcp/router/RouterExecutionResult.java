package com.mikrotikmcp.router;

import java.util.List;

public record RouterExecutionResult(boolean success, String summary, List<String> responses) {
    public String asText() {
        return "success=" + success + "\n" + summary
                + (responses.isEmpty() ? "" : "\nresponses:\n" + String.join("\n", responses));
    }
}
