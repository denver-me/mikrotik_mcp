package com.mikrotikmcp.router.catalog;

import java.util.List;
import java.util.Map;

/** Transport-specific data for a ONE_SHOT command definition. */
public record TransportCommandSpec(
        String command,
        String method,
        String path,
        Map<String, String> parameters,
        Map<String, Object> fixed,
        List<String> passThrough,
        List<String> flags,
        Boolean proplist
) {
    public TransportCommandSpec {
        parameters = parameters == null ? Map.of()
                : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(parameters));
        fixed = fixed == null ? Map.of()
                : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(fixed));
        passThrough = passThrough == null ? List.of() : List.copyOf(passThrough);
        flags = flags == null ? List.of() : List.copyOf(flags);
        proplist = Boolean.TRUE.equals(proplist);
    }
}
