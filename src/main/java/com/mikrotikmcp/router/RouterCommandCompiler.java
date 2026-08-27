package com.mikrotikmcp.router;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Compiles the normalized surface into SSH, API, or REST request shapes. */
public final class RouterCommandCompiler {

    public CompiledRouterCommand compile(SurfaceCommand command, RouterTransportType transport) {
        Objects.requireNonNull(transport, "transport must not be null");
        CommandDefinition definition = SurfaceCommandDictionary.require(command.operation());
        definition.validate(command.parameters(), transport);
        DiagnosticParameterValidator.validate(command);
        return switch (transport) {
            case SSH -> compileSsh(command);
            case API -> compileApi(command);
            case REST -> compileRest(command);
        };
    }

    private CompiledRouterCommand.Ssh compileSsh(SurfaceCommand command) {
        String operation = command.operation();
        Map<String, Object> p = command.parameters();
        String action = operation.substring(operation.lastIndexOf('.') + 1);
        String menu = operation.substring(0, operation.lastIndexOf('.')).replace('.', '/');
        StringBuilder result = new StringBuilder("/").append(menu);

        if (operation.equals("interface.ethernet.monitor")) {
            result.setLength(0);
            result.append("/interface/ethernet monitor numbers=").append(cli(p, "interface"))
                    .append(" once");
            appendProplistCli(result, p.get("proplist"));
        }
        else if (operation.equals("interface.traffic.monitor")) {
            result.setLength(0);
            result.append("/interface monitor-traffic interface=").append(cli(p, "interface"))
                    .append(" once");
            appendProplistCli(result, p.get("proplist"));
        }
        else if (operation.equals("interface.ethernet.cable-test")) {
            result.setLength(0);
            result.append("/interface/ethernet cable-test numbers=").append(cli(p, "interface"));
        }
        else if (operation.endsWith(".list")) {
            result.append(" print");
            appendWhere(result, p.get("where"));
            appendProplistCli(result, p.get("proplist"));
        }
        else if (operation.endsWith(".get")) {
            result.append(" get ").append(cli(p, "id"));
            appendProplistCli(result, p.get("proplist"));
        }
        else if (operation.endsWith(".add")) {
            result.append(" add").append(propertiesCli(p));
        }
        else if (operation.endsWith(".set")) {
            result.append(" set ").append(cli(p, "id")).append(propertiesCli(p));
        }
        else if (operation.endsWith(".enable") || operation.endsWith(".disable")
                || operation.endsWith(".remove")) {
            result.append(' ').append(action)
                    .append(' ').append(cli(p, "id"));
        }
        else if (isPrintSingleton(operation)) {
            result.setLength(0);
            result.append(singletonPath(operation)).append(" print");
            appendProplistCli(result, p.get("proplist"));
        }
        else if (operation.equals("system.reboot")) {
            result.append(" reboot");
        }
        else if (operation.equals("tool.ping") || operation.equals("tool.arp-ping")) {
            result.setLength(0);
            result.append("/ping address=").append(cli(p, "address"));
            appendCliOptions(result, p, pingOptionNames());
            if (operation.equals("tool.arp-ping")) result.append(" arp-ping=yes");
            if (!p.containsKey("count")) result.append(" count=4");
        }
        else if (operation.equals("tool.traceroute")) {
            result.setLength(0);
            result.append("/tool/traceroute address=").append(cli(p, "address"));
            appendCliOptions(result, p, tracerouteOptionNames());
            if (!p.containsKey("count")) result.append(" count=3");
        }
        else if (operation.equals("tool.dns.resolve")) {
            result.setLength(0);
            result.append("/resolve domain-name=").append(cli(p, "name"));
            appendCliOptions(result, p, List.of("server", "type"));
        }
        return new CompiledRouterCommand.Ssh(result.toString());
    }

    private CompiledRouterCommand.Api compileApi(SurfaceCommand command) {
        Map<String, Object> p = command.parameters();
        String operation = command.operation();
        String resource = "/" + operation.substring(0, operation.lastIndexOf('.')).replace('.', '/');
        Map<String, Object> attributes = new LinkedHashMap<>();
        List<String> queries = new ArrayList<>();

        if (operation.equals("interface.ethernet.monitor")) {
            resource = "/interface/ethernet/monitor";
            attributes.put("numbers", required(p, "interface"));
            attributes.put("once", "");
            addProplist(attributes, p.get("proplist"));
        }
        else if (operation.equals("interface.traffic.monitor")) {
            resource = "/interface/monitor-traffic";
            attributes.put("interface", required(p, "interface"));
            attributes.put("once", "");
            addProplist(attributes, p.get("proplist"));
        }
        else if (operation.equals("interface.ethernet.cable-test")) {
            resource = "/interface/ethernet/cable-test";
            attributes.put("numbers", required(p, "interface"));
        }
        else if (operation.endsWith(".list")) {
            resource += "/print";
            addProplist(attributes, p.get("proplist"));
            addQueries(queries, p.get("where"));
        }
        else if (operation.endsWith(".get")) {
            resource += "/print";
            queries.add(".id=" + required(p, "id"));
            addProplist(attributes, p.get("proplist"));
        }
        else if (operation.endsWith(".add")) {
            resource += "/add";
            attributes.putAll(properties(p));
        }
        else if (operation.endsWith(".set") || operation.endsWith(".enable")
                || operation.endsWith(".disable") || operation.endsWith(".remove")) {
            String action = operation.substring(operation.lastIndexOf('.') + 1);
            resource += "/" + action;
            attributes.put(".id", required(p, "id"));
            if (action.equals("enable") || action.equals("disable")) {
                attributes.put("disabled", action.equals("disable") ? "true" : "false");
            }
            if (action.equals("set")) {
                attributes.putAll(properties(p));
            }
        }
        else if (isPrintSingleton(operation)) {
            resource = singletonPath(operation) + "/print";
            addProplist(attributes, p.get("proplist"));
        }
        else if (operation.equals("system.reboot")) {
            resource = "/system/reboot";
        }
        else if (operation.equals("tool.ping") || operation.equals("tool.arp-ping")) {
            resource = "/ping";
            attributes.put("address", required(p, "address"));
            copyOptions(attributes, p, pingOptionNames());
            if (operation.equals("tool.arp-ping")) attributes.put("arp-ping", "yes");
            attributes.putIfAbsent("count", 4);
        }
        else if (operation.equals("tool.traceroute")) {
            resource = "/tool/traceroute";
            attributes.put("address", required(p, "address"));
            copyOptions(attributes, p, tracerouteOptionNames());
            attributes.putIfAbsent("count", 3);
        }
        else if (operation.equals("tool.dns.resolve")) {
            resource = "/resolve";
            attributes.put("domain-name", required(p, "name"));
            copyOptions(attributes, p, List.of("server", "type"));
        }
        return new CompiledRouterCommand.Api(resource, attributes, queries);
    }

    private CompiledRouterCommand.Rest compileRest(SurfaceCommand command) {
        Map<String, Object> p = command.parameters();
        String operation = command.operation();
        String resource = "/rest/" + operation.substring(0, operation.lastIndexOf('.')).replace('.', '/');
        Map<String, Object> query = new LinkedHashMap<>();
        Map<String, Object> body = new LinkedHashMap<>();

        if (operation.equals("interface.ethernet.monitor")) {
            body.put("numbers", required(p, "interface"));
            body.put("once", "");
            addProplist(body, p.get("proplist"));
            return new CompiledRouterCommand.Rest("POST", "/rest/interface/ethernet/monitor", query, body);
        }
        if (operation.equals("interface.traffic.monitor")) {
            body.put("interface", required(p, "interface"));
            body.put("once", "");
            addProplist(body, p.get("proplist"));
            return new CompiledRouterCommand.Rest("POST", "/rest/interface/monitor-traffic", query, body);
        }
        if (operation.equals("interface.ethernet.cable-test")) {
            body.put("numbers", required(p, "interface"));
            return new CompiledRouterCommand.Rest("POST", "/rest/interface/ethernet/cable-test", query, body);
        }
        if (operation.endsWith(".list")) {
            addRestWhere(query, p.get("where"));
            addRestProplist(query, p.get("proplist"));
            return new CompiledRouterCommand.Rest("GET", resource, query, body);
        }
        if (operation.endsWith(".get")) {
            return new CompiledRouterCommand.Rest("GET", resource + "/" + path(required(p, "id")), query, body);
        }
        if (operation.endsWith(".add")) {
            body.putAll(properties(p));
            return new CompiledRouterCommand.Rest("PUT", resource, query, body);
        }
        if (operation.endsWith(".set") || operation.endsWith(".enable")
                || operation.endsWith(".disable")) {
            String action = operation.substring(operation.lastIndexOf('.') + 1);
            if (action.equals("set")) {
                body.putAll(properties(p));
            }
            else {
                body.put("disabled", action.equals("disable"));
            }
            return new CompiledRouterCommand.Rest(
                    "PATCH", resource + "/" + path(required(p, "id")), query, body);
        }
        if (operation.endsWith(".remove")) {
            return new CompiledRouterCommand.Rest("DELETE", resource + "/" + path(required(p, "id")), query, body);
        }
        if (isPrintSingleton(operation)) {
            resource = "/rest" + singletonPath(operation);
            addRestProplist(query, p.get("proplist"));
            return new CompiledRouterCommand.Rest("GET", resource, query, body);
        }
        if (operation.equals("system.reboot")) {
            return new CompiledRouterCommand.Rest("POST", "/rest/system/reboot", query, body);
        }
        if (operation.equals("tool.ping") || operation.equals("tool.arp-ping")) {
            body.put("address", required(p, "address"));
            copyOptions(body, p, pingOptionNames());
            if (operation.equals("tool.arp-ping")) body.put("arp-ping", "yes");
            body.putIfAbsent("count", 4);
            return new CompiledRouterCommand.Rest("POST", "/rest/ping", query, body);
        }
        if (operation.equals("tool.traceroute")) {
            body.put("address", required(p, "address"));
            copyOptions(body, p, tracerouteOptionNames());
            body.putIfAbsent("count", 3);
            return new CompiledRouterCommand.Rest("POST", "/rest/tool/traceroute", query, body);
        }
        if (operation.equals("tool.dns.resolve")) {
            body.put("domain-name", required(p, "name"));
            copyOptions(body, p, List.of("server", "type"));
            return new CompiledRouterCommand.Rest("POST", "/rest/resolve", query, body);
        }
        throw new IllegalArgumentException("No REST compiler for " + operation);
    }

    private static Map<String, Object> properties(Map<String, Object> parameters) {
        Object value = parameters.get("properties");
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("properties must be an object");
        }
        return map.entrySet().stream().collect(Collectors.toMap(
                entry -> String.valueOf(entry.getKey()),
                entry -> entry.getValue(),
                (left, right) -> right,
                LinkedHashMap::new));
    }

    private static String propertiesCli(Map<String, Object> parameters) {
        return properties(parameters).entrySet().stream()
                .map(entry -> " " + entry.getKey() + "=" + cliValue(entry.getValue()))
                .collect(Collectors.joining());
    }

    private static String cli(Map<String, Object> parameters, String key) {
        return cliValue(required(parameters, key));
    }

    private static Object required(Map<String, Object> parameters, String key) {
        Object value = parameters.get(key);
        if (value == null || String.valueOf(value).isBlank()) {
            throw new IllegalArgumentException("Missing parameter: " + key);
        }
        return value;
    }

    private static String cliValue(Object value) {
        String text = String.valueOf(value);
        return text.matches("[A-Za-z0-9_.*:/@+,=-]+") ? text : '"' + text.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    private static void appendWhere(StringBuilder builder, Object where) {
        if (where instanceof Map<?, ?> map && !map.isEmpty()) {
            builder.append(" where");
            map.forEach((key, value) -> builder.append(' ').append(key).append('=').append(cliValue(value)));
        }
    }

    private static void appendProplistCli(StringBuilder builder, Object proplist) {
        if (proplist != null) {
            builder.append(" proplist=").append(cliValue(proplist));
        }
    }

    private static void addProplist(Map<String, Object> attributes, Object proplist) {
        if (proplist != null) {
            attributes.put(".proplist", proplist);
        }
    }

    private static void addQueries(List<String> queries, Object where) {
        if (where instanceof Map<?, ?> map) {
            map.forEach((key, value) -> queries.add(String.valueOf(key) + "=" + value));
        }
    }

    private static void addRestWhere(Map<String, Object> query, Object where) {
        if (where instanceof Map<?, ?> map) {
            map.forEach((key, value) -> query.put(String.valueOf(key), value));
        }
    }

    private static void addRestProplist(Map<String, Object> query, Object proplist) {
        if (proplist != null) {
            query.put(".proplist", proplist);
        }
    }

    private static String path(Object value) {
        return String.valueOf(value).replace("/", "%2F");
    }

    private static boolean isPrintSingleton(String operation) {
        return Set.of("system.resource", "system.identity", "system.health", "system.routerboard",
                "ip.dns.status").contains(operation);
    }

    private static String singletonPath(String operation) {
        return switch (operation) {
            case "system.resource" -> "/system/resource";
            case "system.identity" -> "/system/identity";
            case "system.health" -> "/system/health";
            case "system.routerboard" -> "/system/routerboard";
            case "ip.dns.status" -> "/ip/dns";
            default -> throw new IllegalArgumentException("Not a singleton operation: " + operation);
        };
    }

    private static List<String> pingOptionNames() {
        return List.of("count", "interval", "timeout", "size", "ttl", "src-address", "interface",
                "routing-table", "dscp");
    }

    private static List<String> tracerouteOptionNames() {
        return List.of("count", "max-hops", "timeout", "protocol", "port", "src-address", "interface",
                "routing-table", "use-dns");
    }

    private static void appendCliOptions(StringBuilder result, Map<String, Object> parameters, List<String> names) {
        for (String name : names) {
            if (parameters.containsKey(name)) result.append(' ').append(name).append('=').append(cliValue(parameters.get(name)));
        }
    }

    private static void copyOptions(Map<String, Object> target, Map<String, Object> parameters, List<String> names) {
        for (String name : names) {
            if (parameters.containsKey(name)) target.put(name, parameters.get(name));
        }
    }
}
