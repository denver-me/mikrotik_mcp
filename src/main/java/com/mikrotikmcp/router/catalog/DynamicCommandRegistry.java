package com.mikrotikmcp.router.catalog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/** Immutable snapshots with automatic reload when user JSON files change. */
final class DynamicCommandRegistry {
    private static final Logger LOG = Logger.getLogger(DynamicCommandRegistry.class.getName());
    private final CommandDefinitionLoader loader;
    private final Path userDirectory;
    private final Map<String, CommandDefinition> builtIns;
    private volatile Map<String, CommandDefinition> snapshot;
    private volatile long fingerprint = Long.MIN_VALUE;

    DynamicCommandRegistry(CommandDefinitionLoader loader, Path userDirectory) {
        this.loader = loader;
        this.userDirectory = userDirectory;
        try {
            Files.createDirectories(userDirectory);
        }
        catch (IOException exception) {
            LOG.warning(() -> "Could not create user command directory " + userDirectory + ": "
                    + exception.getMessage());
        }
        this.builtIns = Collections.unmodifiableMap(new LinkedHashMap<>(loader.loadBuiltIns()));
        this.snapshot = builtIns;
        reloadIfChanged();
    }

    List<CommandDefinition> all() {
        reloadIfChanged();
        return List.copyOf(snapshot.values());
    }

    CommandDefinition require(String operation) {
        reloadIfChanged();
        CommandDefinition definition = snapshot.get(operation);
        if (definition == null) throw new IllegalArgumentException("Unknown surface operation: " + operation);
        return definition;
    }

    synchronized void forceReload() {
        fingerprint = Long.MIN_VALUE;
        reloadIfChanged();
    }

    Path userDirectory() {
        return userDirectory;
    }

    private synchronized void reloadIfChanged() {
        long current = fingerprint(userDirectory);
        if (current == fingerprint) return;
        try {
            Map<String, CommandDefinition> merged = new LinkedHashMap<>(builtIns);
            Map<String, CommandDefinition> userCommands = loader.loadUserCatalogs(userDirectory);
            for (Map.Entry<String, CommandDefinition> entry : userCommands.entrySet()) {
                CommandDefinition builtIn = builtIns.get(entry.getKey());
                if (builtIn != null && builtIn.mutating() && !entry.getValue().mutating()) {
                    throw new IllegalArgumentException("User override may not mark mutating built-in operation "
                            + entry.getKey() + " as read-only");
                }
                merged.put(entry.getKey(), entry.getValue());
            }
            snapshot = Collections.unmodifiableMap(merged);
            fingerprint = current;
            LOG.info(() -> "Loaded " + snapshot.size() + " RouterOS commands ("
                    + userCommands.size() + " user definitions) from " + userDirectory);
        }
        catch (RuntimeException exception) {
            fingerprint = current;
            LOG.warning(() -> "Rejected command catalog reload from " + userDirectory + ": "
                    + exception.getMessage());
        }
    }

    private static long fingerprint(Path directory) {
        if (!Files.isDirectory(directory)) return 0L;
        try (var files = Files.list(directory)) {
            long result = 17L;
            for (Path file : files.filter(path -> path.getFileName().toString().toLowerCase().endsWith(".json"))
                    .sorted().toList()) {
                result = 31L * result + file.getFileName().toString().hashCode();
                result = 31L * result + Files.size(file);
                result = 31L * result + Files.getLastModifiedTime(file).toMillis();
            }
            return result;
        }
        catch (IOException exception) {
            return Long.MIN_VALUE + 1;
        }
    }
}
