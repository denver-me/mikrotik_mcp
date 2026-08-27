package com.mikrotikmcp.router;

import java.util.Map;

/** Operation-specific validation for bounded, one-shot diagnostic calls. */
final class DiagnosticParameterValidator {
    private DiagnosticParameterValidator() {
    }

    static void validate(SurfaceCommand command) {
        Map<String, Object> parameters = command.parameters();
        integerRange(parameters, "count", 1, 100);
        integerRange(parameters, "max-hops", 1, 255);
        integerRange(parameters, "size", 1, 65_500);
        integerRange(parameters, "ttl", 1, 255);
        integerRange(parameters, "dscp", 0, 63);
        integerRange(parameters, "port", 1, 65_535);
        if (parameters.containsKey("where") && !(parameters.get("where") instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("where must be an object");
        }
        if (parameters.containsKey("proplist") && !(parameters.get("proplist") instanceof String)) {
            throw new IllegalArgumentException("proplist must be a comma-separated string");
        }
    }

    private static void integerRange(Map<String, Object> parameters, String key, int minimum, int maximum) {
        if (!parameters.containsKey(key)) return;
        Object raw = parameters.get(key);
        int value;
        try {
            value = raw instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(raw));
        }
        catch (NumberFormatException exception) {
            throw new IllegalArgumentException(key + " must be an integer");
        }
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(key + " must be between " + minimum + " and " + maximum);
        }
    }
}
