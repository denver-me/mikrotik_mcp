package com.mikrotikmcp.router;

import java.util.List;
import java.util.Set;

/** Metadata exposed to agents by the command-library tool. */
public record CommandDefinition(
        String operation,
        String description,
        boolean mutating,
        List<String> parameters,
        Set<RouterTransportType> transports
) {
    public CommandDefinition {
        parameters = List.copyOf(parameters);
        transports = Set.copyOf(transports);
    }
}
