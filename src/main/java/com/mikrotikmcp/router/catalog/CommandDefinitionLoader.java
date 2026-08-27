package com.mikrotikmcp.router.catalog;

import io.modelcontextprotocol.json.McpJsonDefaults;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Loads and validates bundled and user-editable command catalogs. */
public final class CommandDefinitionLoader {
    public static final int SCHEMA_VERSION = 1;
    private static final String BUILTIN_RESOURCE = "/router-commands.json";

    public Map<String, CommandDefinition> loadBuiltIns() {
        try (InputStream input = CommandDefinitionLoader.class.getResourceAsStream(BUILTIN_RESOURCE)) {
            if (input == null) throw new IllegalStateException("Missing built-in command catalog " + BUILTIN_RESOURCE);
            return index(read(input, BUILTIN_RESOURCE), BUILTIN_RESOURCE);
        }
        catch (IOException exception) {
            throw new IllegalStateException("Could not load built-in command catalog", exception);
        }
    }

    public Map<String, CommandDefinition> loadUserCatalogs(Path directory) {
        Map<String, CommandDefinition> commands = new LinkedHashMap<>();
        if (!Files.isDirectory(directory)) return commands;
        try (var files = Files.list(directory)) {
            for (Path file : files.filter(path -> path.getFileName().toString().toLowerCase().endsWith(".json"))
                    .sorted().toList()) {
                try (InputStream input = Files.newInputStream(file)) {
                    Map<String, CommandDefinition> loaded = index(read(input, file.toString()), file.toString());
                    loaded.forEach((operation, definition) -> {
                        if (commands.put(operation, definition) != null) {
                            throw new IllegalArgumentException("Duplicate user operation " + operation);
                        }
                    });
                }
            }
            return commands;
        }
        catch (IOException exception) {
            throw new IllegalStateException("Could not load user command catalogs from " + directory, exception);
        }
    }

    public static Path defaultUserDirectory() {
        String appData = System.getenv("APPDATA");
        Path base = appData == null || appData.isBlank()
                ? Path.of(System.getProperty("user.home"), ".mikrotik-mcp")
                : Path.of(appData, "MikroTikMcp");
        return base.resolve("commands.d");
    }

    private static CommandCatalog read(InputStream input, String source) throws IOException {
        try {
            CommandCatalog catalog = McpJsonDefaults.getMapper().readValue(input.readAllBytes(), CommandCatalog.class);
            if (catalog.schemaVersion() != SCHEMA_VERSION) {
                throw new IllegalArgumentException(source + ": unsupported schemaVersion " + catalog.schemaVersion());
            }
            return catalog;
        }
        catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid command catalog " + source + ": " + exception.getMessage(), exception);
        }
    }

    private static Map<String, CommandDefinition> index(CommandCatalog catalog, String source) {
        Map<String, CommandDefinition> commands = new LinkedHashMap<>();
        for (CommandDefinition definition : catalog.commands()) {
            definition.validateConfiguration(source);
            if (commands.put(definition.operation(), definition) != null) {
                throw new IllegalArgumentException(source + ": duplicate operation " + definition.operation());
            }
        }
        return commands;
    }
}
