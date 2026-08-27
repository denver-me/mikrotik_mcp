package com.mikrotikmcp.router;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Metadata exposed to agents by the command-library tool. */
public record CommandDefinition(
        String operation,
        String description,
        boolean mutating,
        List<String> requiredParameters,
        List<String> optionalParameters,
        Set<RouterTransportType> transports
) {
    public CommandDefinition {
        requiredParameters = List.copyOf(requiredParameters);
        optionalParameters = List.copyOf(optionalParameters);
        transports = Set.copyOf(transports);
    }

    public List<String> parameters() {
        return java.util.stream.Stream.concat(requiredParameters.stream(), optionalParameters.stream()).toList();
    }

    public void validate(Map<String, Object> parameters, RouterTransportType transport) {
        if (!transports.contains(transport)) {
            throw new IllegalArgumentException(operation + " is not supported over " + transport);
        }
        for (String required : requiredParameters) {
            Object value = parameters.get(required);
            if (value == null || String.valueOf(value).isBlank()) {
                throw new IllegalArgumentException("Missing parameter: " + required);
            }
        }
        for (String supplied : parameters.keySet()) {
            if (!requiredParameters.contains(supplied) && !optionalParameters.contains(supplied)) {
                throw new IllegalArgumentException("Unsupported parameter for " + operation + ": " + supplied);
            }
        }
    }
}
