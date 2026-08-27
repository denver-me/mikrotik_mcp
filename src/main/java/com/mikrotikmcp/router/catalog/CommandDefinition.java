package com.mikrotikmcp.router.catalog;

import com.mikrotikmcp.router.model.RouterTransportType;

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
        Set<RouterTransportType> transports,
        CommandShape shape,
        String resource,
        String action,
        Map<String, Object> defaults,
        Map<String, NumericRange> numericRanges,
        Map<RouterTransportType, TransportCommandSpec> transportCommands
) {
    public CommandDefinition {
        requiredParameters = requiredParameters == null ? List.of() : List.copyOf(requiredParameters);
        optionalParameters = optionalParameters == null ? List.of() : List.copyOf(optionalParameters);
        transports = transports == null || transports.isEmpty()
                ? Set.of(RouterTransportType.SSH, RouterTransportType.API, RouterTransportType.REST)
                : Set.copyOf(transports);
        defaults = defaults == null ? Map.of()
                : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(defaults));
        numericRanges = numericRanges == null ? Map.of()
                : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(numericRanges));
        transportCommands = transportCommands == null ? Map.of()
                : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(transportCommands));
    }

    public List<String> parameters() {
        return java.util.stream.Stream.concat(requiredParameters.stream(), optionalParameters.stream()).toList();
    }

    public void validate(Map<String, Object> parameters, RouterTransportType transport) {
        if (!transports.contains(transport)) {
            throw new IllegalArgumentException(operation + " is not supported over " + transport);
        }
        Map<String, Object> effective = new java.util.LinkedHashMap<>(defaults);
        effective.putAll(parameters);
        for (String required : requiredParameters) {
            Object value = effective.get(required);
            if (value == null || String.valueOf(value).isBlank()) {
                throw new IllegalArgumentException("Missing parameter: " + required);
            }
        }
        for (String supplied : parameters.keySet()) {
            if (!requiredParameters.contains(supplied) && !optionalParameters.contains(supplied)) {
                throw new IllegalArgumentException("Unsupported parameter for " + operation + ": " + supplied);
            }
        }
        for (Map.Entry<String, NumericRange> rangeEntry : numericRanges.entrySet()) {
            if (!effective.containsKey(rangeEntry.getKey())) continue;
            Object raw = effective.get(rangeEntry.getKey());
            int value;
            try {
                value = raw instanceof Number number
                        ? number.intValue() : Integer.parseInt(String.valueOf(raw));
            }
            catch (NumberFormatException exception) {
                throw new IllegalArgumentException(rangeEntry.getKey() + " must be an integer");
            }
            NumericRange range = rangeEntry.getValue();
            if (value < range.minimum() || value > range.maximum()) {
                throw new IllegalArgumentException(rangeEntry.getKey() + " must be between "
                        + range.minimum() + " and " + range.maximum());
            }
        }
        if (effective.containsKey("where") && !(effective.get("where") instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("where must be an object");
        }
        if (effective.containsKey("properties") && !(effective.get("properties") instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("properties must be an object");
        }
        if (effective.containsKey("proplist") && !(effective.get("proplist") instanceof String)) {
            throw new IllegalArgumentException("proplist must be a comma-separated string");
        }
    }

    public Map<String, Object> effectiveParameters(Map<String, Object> supplied) {
        Map<String, Object> effective = new java.util.LinkedHashMap<>(defaults);
        effective.putAll(supplied);
        return effective;
    }

    public void validateConfiguration(String source) {
        if (operation == null || !operation.matches("[a-z0-9][a-z0-9.-]*")) {
            throw new IllegalArgumentException(source + ": invalid operation name: " + operation);
        }
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException(source + ": " + operation + " requires a description");
        }
        if (shape == null) throw new IllegalArgumentException(source + ": " + operation + " requires shape");
        if (transports.isEmpty()) throw new IllegalArgumentException(source + ": " + operation + " requires transports");
        if (shape == CommandShape.ONE_SHOT) {
            for (RouterTransportType transport : transports) {
                TransportCommandSpec spec = transportCommands.get(transport);
                if (spec == null) throw new IllegalArgumentException(source + ": " + operation
                        + " requires a " + transport + " command specification");
                if ((transport == RouterTransportType.SSH || transport == RouterTransportType.API)
                        && (spec.command() == null || !spec.command().startsWith("/"))) {
                    throw new IllegalArgumentException(source + ": " + operation + " has invalid "
                            + transport + " command");
                }
                if (transport == RouterTransportType.REST
                        && (spec.method() == null || spec.path() == null || !spec.path().startsWith("/rest/"))) {
                    throw new IllegalArgumentException(source + ": " + operation + " has invalid REST specification");
                }
            }
        }
        else if (resource == null || !resource.startsWith("/")) {
            throw new IllegalArgumentException(source + ": " + operation + " requires an absolute RouterOS resource");
        }
        java.util.HashSet<String> names = new java.util.HashSet<>();
        for (String name : parameters()) {
            if (!names.add(name)) throw new IllegalArgumentException(source + ": duplicate parameter " + name);
        }
        if (!names.containsAll(defaults.keySet()) || !names.containsAll(numericRanges.keySet())) {
            throw new IllegalArgumentException(source + ": defaults and ranges must reference declared parameters");
        }
    }
}
