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
        add(commands, "interface.list", "List interfaces and operational state", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "interface.get", "Read one interface", false,
                List.of("id"), List.of("proplist"));
        add(commands, "interface.add", "Create an interface entry", true,
                List.of("properties"), List.of());
        add(commands, "interface.set", "Update an interface entry", true,
                List.of("id", "properties"), List.of());
        add(commands, "interface.enable", "Enable an interface", true,
                List.of("id"), List.of());
        add(commands, "interface.disable", "Disable an interface", true,
                List.of("id"), List.of());
        add(commands, "interface.remove", "Remove an interface entry", true,
                List.of("id"), List.of());
        add(commands, "interface.ethernet.monitor", "Read one Ethernet interface's live link status once", false,
                List.of("interface"), List.of("proplist"));
        add(commands, "interface.traffic.monitor", "Read one interface's traffic counters once", false,
                List.of("interface"), List.of("proplist"));
        add(commands, "interface.ethernet.cable-test", "Run a cable test on one Ethernet interface", true,
                List.of("interface"), List.of());
        add(commands, "interface.bridge.host.list", "List MAC addresses learned by bridges", false,
                List.of(), List.of("where", "proplist"));

        add(commands, "ip.address.list", "List IP addresses", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "ip.address.add", "Create an IP address", true,
                List.of("properties"), List.of());
        add(commands, "ip.address.remove", "Remove an IP address", true,
                List.of("id"), List.of());
        add(commands, "ip.arp.list", "List ARP and neighbor-cache entries", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "ip.arp.get", "Read one ARP entry", false,
                List.of("id"), List.of("proplist"));
        add(commands, "ip.neighbor.list", "List discovered MikroTik and LLDP neighbors", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "ipv6.neighbor.list", "List IPv6 neighbor-discovery cache entries", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "ip.dhcp-server.lease.list", "List DHCP leases and bound client state", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "ip.route.list", "List IP routes and active route state", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "ip.route.get", "Read one IP route", false,
                List.of("id"), List.of("proplist"));
        add(commands, "ip.route.add", "Create an IP route", true,
                List.of("properties"), List.of());
        add(commands, "ip.route.remove", "Remove an IP route", true,
                List.of("id"), List.of());
        add(commands, "ip.firewall.connection.list", "List tracked firewall connections", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "routing.rule.list", "List policy-routing rules", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "routing.bgp.session.list", "List RouterOS v7 BGP session state", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "routing.ospf.neighbor.list", "List RouterOS v7 OSPF neighbor state", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "ip.dns.status", "Read DNS resolver configuration and cache statistics", false,
                List.of(), List.of("proplist"));
        add(commands, "ip.dns.cache.list", "List normal DNS cache entries", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "ip.dns.cache.all.list", "List all DNS cache records including PTR records", false,
                List.of(), List.of("where", "proplist"));

        add(commands, "system.resource", "Read CPU, memory, storage, uptime, and RouterOS version", false,
                List.of(), List.of("proplist"));
        add(commands, "system.health", "Read board voltage, temperature, fan, and power health sensors", false,
                List.of(), List.of("proplist"));
        add(commands, "system.routerboard", "Read RouterBOARD firmware and hardware information", false,
                List.of(), List.of("proplist"));
        add(commands, "system.package.list", "List installed RouterOS packages and versions", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "system.history.list", "List recent configuration changes", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "system.identity", "Read the router identity", false,
                List.of(), List.of());
        add(commands, "log.list", "List recent RouterOS log entries", false,
                List.of(), List.of("where", "proplist"));
        add(commands, "system.reboot", "Reboot the router", true,
                List.of(), List.of());

        List<String> pingOptions = List.of("count", "interval", "timeout", "size", "ttl", "src-address",
                "interface", "routing-table", "dscp");
        add(commands, "tool.ping", "Run a bounded native ICMP ping from the router", false,
                List.of("address"), pingOptions);
        add(commands, "tool.arp-ping", "Run a bounded native ARP ping from the router", false,
                List.of("address"), pingOptions);
        add(commands, "tool.traceroute", "Trace the routed path from the router to a destination", false,
                List.of("address"), List.of("count", "max-hops", "timeout", "protocol", "port",
                        "src-address", "interface", "routing-table", "use-dns"));
        add(commands, "tool.dns.resolve", "Resolve a DNS name using the router's resolver", false,
                List.of("name"), List.of("server", "type"));
        return commands;
    }

    private static void add(
            Map<String, CommandDefinition> commands,
            String operation,
            String description,
            boolean mutating,
            List<String> requiredParameters,
            List<String> optionalParameters
    ) {
        commands.put(operation, new CommandDefinition(
                operation, description, mutating, requiredParameters, optionalParameters, ALL));
    }
}
