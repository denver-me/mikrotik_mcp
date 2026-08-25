package com.mikrotikmcp.router;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Compiles the normalized surface into SSH, API, or REST request shapes. */
public final class RouterCommandCompiler {

    public CompiledRouterCommand compile(SurfaceCommand command, RouterTransportType transport) {
        Objects.requireNonNull(transport, "transport must not be null");
        SurfaceCommandDictionary.require(command.operation());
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

        if (operation.endsWith(".list")) {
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
        else if (operation.equals("system.resource") || operation.equals("system.identity")) {
            result.setLength(0);
            result.append(operation.equals("system.resource")
                    ? "/system/resource print" : "/system/identity print");
            appendProplistCli(result, p.get("proplist"));
        }
        else if (operation.equals("system.reboot")) {
            result.append(" reboot");
        }
        else if (operation.equals("tool.ping")) {
            result.setLength(0);
            result.append("/ping address=").append(cli(p, "address"));
            if (p.containsKey("count")) {
                result.append(" count=").append(cli(p, "count"));
            }
        }
        return new CompiledRouterCommand.Ssh(result.toString());
    }

    private CompiledRouterCommand.Api compileApi(SurfaceCommand command) {
        Map<String, Object> p = command.parameters();
        String operation = command.operation();
        String resource = "/" + operation.substring(0, operation.lastIndexOf('.')).replace('.', '/');
        Map<String, Object> attributes = new LinkedHashMap<>();
        List<String> queries = new ArrayList<>();

        if (operation.endsWith(".list")) {
            resource += "/print";
            addProplist(attributes, p.get("proplist"));
            addQueries(queries, p.get("where"));
        }
        else if (operation.endsWith(".get")) {
            resource += "/print";
            attributes.put(".id", required(p, "id"));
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
        else if (operation.equals("system.resource") || operation.equals("system.identity")) {
            resource = operation.equals("system.resource")
                    ? "/system/resource/print" : "/system/identity/print";
            addProplist(attributes, p.get("proplist"));
        }
        else if (operation.equals("system.reboot")) {
            resource = "/system/reboot";
        }
        else if (operation.equals("tool.ping")) {
            resource = "/ping";
            attributes.put("address", required(p, "address"));
            if (p.containsKey("count")) {
                attributes.put("count", p.get("count"));
            }
        }
        return new CompiledRouterCommand.Api(resource, attributes, queries);
    }

    private CompiledRouterCommand.Rest compileRest(SurfaceCommand command) {
        Map<String, Object> p = command.parameters();
        String operation = command.operation();
        String resource = "/rest/" + operation.substring(0, operation.lastIndexOf('.')).replace('.', '/');
        Map<String, Object> query = new LinkedHashMap<>();
        Map<String, Object> body = new LinkedHashMap<>();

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
        if (operation.equals("system.resource") || operation.equals("system.identity")) {
            resource = operation.equals("system.resource")
                    ? "/rest/system/resource" : "/rest/system/identity";
            addRestProplist(query, p.get("proplist"));
            return new CompiledRouterCommand.Rest("GET", resource, query, body);
        }
        if (operation.equals("system.reboot")) {
            return new CompiledRouterCommand.Rest("POST", "/rest/system/reboot", query, body);
        }
        if (operation.equals("tool.ping")) {
            body.put("address", required(p, "address"));
            if (p.containsKey("count")) {
                body.put("count", p.get("count"));
            }
            return new CompiledRouterCommand.Rest("POST", "/rest/ping", query, body);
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
}
