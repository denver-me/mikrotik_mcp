package com.mikrotikmcp.router.catalog;

import java.util.List;

/** Root object of a bundled or user-provided command JSON file. */
public record CommandCatalog(int schemaVersion, List<CommandDefinition> commands) {
    public CommandCatalog {
        commands = commands == null ? List.of() : List.copyOf(commands);
    }
}
