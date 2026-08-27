package com.mikrotikmcp.router.model;

import java.util.Map;

/** A transport-neutral operation from the agent-facing command surface. */
public record SurfaceCommand(String operation, Map<String, Object> parameters) {

    public SurfaceCommand {
        if (operation == null || operation.isBlank()) {
            throw new IllegalArgumentException("operation must not be blank");
        }
        parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
    }
}
