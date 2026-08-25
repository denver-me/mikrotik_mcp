package com.mikrotikmcp.router;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Versioned, agent-facing command surface. Add operations here before adding
 * transport-specific compiler branches.
 */
public final class SurfaceCommandDictionary {

    private static final Set<RouterTransportType> ALL = Set.of(
            RouterTransportType.SSH, RouterTransportType.API, RouterTransportType.REST);

    private static final Map<String, CommandDefinition> COMMANDS = createCommands();

    private SurfaceCommandDictionary() {
    }

    public static List<CommandDefinition> all() {
        return List.copyOf(COMMANDS.values());
    }

    public static CommandDefinition require(String operation) {
        CommandDefinition definition = COMMANDS.get(operation);
        if (definition == null) {
            throw new IllegalArgumentException("Unknown surface operation: " + operation);
        }
        return definition;
    }

    private static Map<String, CommandDefinition> createCommands() {
        Map<String, CommandDefinition> commands = new LinkedHashMap<>();
        add(commands, "interface.list", "List interfaces", false, List.of("where", "proplist"));
        add(commands, "interface.get", "Read one interface", false, List.of("id", "proplist"));
        add(commands, "interface.add", "Create an interface entry", true, List.of("properties"));
        add(commands, "interface.set", "Update an interface entry", true, List.of("id", "properties"));
        add(commands, "interface.enable", "Enable an interface", true, List.of("id"));
        add(commands, "interface.disable", "Disable an interface", true, List.of("id"));
        add(commands, "interface.remove", "Remove an interface entry", true, List.of("id"));

        add(commands, "ip.address.list", "List IP addresses", false, List.of("where", "proplist"));
        add(commands, "ip.address.add", "Create an IP address", true, List.of("properties"));
        add(commands, "ip.address.remove", "Remove an IP address", true, List.of("id"));
        add(commands, "ip.route.list", "List IP routes", false, List.of("where", "proplist"));
        add(commands, "ip.route.add", "Create an IP route", true, List.of("properties"));
        add(commands, "ip.route.remove", "Remove an IP route", true, List.of("id"));

        add(commands, "system.resource", "Read system resource information", false, List.of("proplist"));
        add(commands, "system.identity", "Read the router identity", false, List.of());
        add(commands, "system.reboot", "Reboot the router", true, List.of());
        add(commands, "tool.ping", "Ping a host from the router", false, List.of("address", "count"));
        return commands;
    }

    private static void add(
            Map<String, CommandDefinition> commands,
            String operation,
            String description,
            boolean mutating,
            List<String> parameters
    ) {
        commands.put(operation, new CommandDefinition(operation, description, mutating, parameters, ALL));
    }
}
