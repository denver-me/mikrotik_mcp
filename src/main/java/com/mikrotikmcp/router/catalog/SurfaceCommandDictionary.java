package com.mikrotikmcp.router.catalog;

import java.nio.file.Path;
import java.util.List;

/** Dynamic, versioned, agent-facing command registry backed by JSON catalogs. */
public final class SurfaceCommandDictionary {
    private static final DynamicCommandRegistry REGISTRY = new DynamicCommandRegistry(
            new CommandDefinitionLoader(), CommandDefinitionLoader.defaultUserDirectory());

    private SurfaceCommandDictionary() {
    }

    public static List<CommandDefinition> all() {
        return REGISTRY.all();
    }

    public static CommandDefinition require(String operation) {
        return REGISTRY.require(operation);
    }

    public static void reload() {
        REGISTRY.forceReload();
    }

    public static Path userDirectory() {
        return REGISTRY.userDirectory();
    }
}
