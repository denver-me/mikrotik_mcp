package com.mikrotikmcp.router.command;

import com.mikrotikmcp.router.catalog.CommandDefinition;
import com.mikrotikmcp.router.catalog.SurfaceCommandDictionary;
import com.mikrotikmcp.router.catalog.TransportCommandSpec;
import com.mikrotikmcp.router.model.CompiledRouterCommand;
import com.mikrotikmcp.router.model.RouterTransportType;
import com.mikrotikmcp.router.model.SurfaceCommand;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Generic compiler driven entirely by command definitions from the JSON registry. */
public final class RouterCommandCompiler {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([a-zA-Z0-9_.-]+)}}");
    private final Function<String, CommandDefinition> resolver;

    public RouterCommandCompiler() {
        this(SurfaceCommandDictionary::require);
    }

    public RouterCommandCompiler(Function<String, CommandDefinition> resolver) {
        this.resolver = resolver;
    }

    public CompiledRouterCommand compile(SurfaceCommand command, RouterTransportType transport) {
        Objects.requireNonNull(transport, "transport must not be null");
        CommandDefinition definition = resolver.apply(command.operation());
        definition.validate(command.parameters(), transport);
        Map<String, Object> parameters = definition.effectiveParameters(command.parameters());
        return switch (transport) {
            case SSH -> compileSsh(definition, parameters);
            case API -> compileApi(definition, parameters);
            case REST -> compileRest(definition, parameters);
        };
    }

    private CompiledRouterCommand.Ssh compileSsh(CommandDefinition definition, Map<String, Object> p) {
        StringBuilder result = new StringBuilder();
        switch (definition.shape()) {
            case RESOURCE_LIST -> {
                result.append(definition.resource()).append(" print");
                appendWhere(result, p.get("where"));
                appendProplistCli(result, p.get("proplist"));
            }
            case RESOURCE_GET -> {
                result.append(definition.resource()).append(" get ").append(cli(p, "id"));
                appendProplistCli(result, p.get("proplist"));
            }
            case RESOURCE_ADD -> result.append(definition.resource()).append(" add").append(propertiesCli(p));
            case RESOURCE_SET -> result.append(definition.resource()).append(" set ").append(cli(p, "id"))
                    .append(propertiesCli(p));
            case RESOURCE_ID_ACTION -> result.append(definition.resource()).append(' ')
                    .append(definition.action()).append(' ').append(cli(p, "id"));
            case SINGLETON_PRINT -> {
                result.append(definition.resource()).append(" print");
                appendProplistCli(result, p.get("proplist"));
            }
            case ONE_SHOT -> compileSshOneShot(result, definition.transportCommands().get(RouterTransportType.SSH), p);
        }
        return new CompiledRouterCommand.Ssh(result.toString());
    }

    private CompiledRouterCommand.Api compileApi(CommandDefinition definition, Map<String, Object> p) {
        String command;
        Map<String, Object> attributes = new LinkedHashMap<>();
        List<String> queries = new ArrayList<>();
        switch (definition.shape()) {
            case RESOURCE_LIST -> {
                command = definition.resource() + "/print";
                addProplist(attributes, p.get("proplist"));
                addQueries(queries, p.get("where"));
            }
            case RESOURCE_GET -> {
                command = definition.resource() + "/print";
                queries.add(".id=" + required(p, "id"));
                addProplist(attributes, p.get("proplist"));
            }
            case RESOURCE_ADD -> {
                command = definition.resource() + "/add";
                attributes.putAll(properties(p));
            }
            case RESOURCE_SET -> {
                command = definition.resource() + "/set";
                attributes.put(".id", required(p, "id"));
                attributes.putAll(properties(p));
            }
            case RESOURCE_ID_ACTION -> {
                command = definition.resource() + "/" + definition.action();
                attributes.put(".id", required(p, "id"));
                if (definition.action().equals("enable") || definition.action().equals("disable")) {
                    attributes.put("disabled", definition.action().equals("disable") ? "true" : "false");
                }
            }
            case SINGLETON_PRINT -> {
                command = definition.resource() + "/print";
                addProplist(attributes, p.get("proplist"));
            }
            case ONE_SHOT -> {
                TransportCommandSpec spec = definition.transportCommands().get(RouterTransportType.API);
                command = resolveTemplate(spec.command(), p, false);
                populateOneShot(attributes, spec, p);
            }
            default -> throw new IllegalArgumentException("Unsupported API command shape " + definition.shape());
        }
        return new CompiledRouterCommand.Api(command, attributes, queries);
    }

    private CompiledRouterCommand.Rest compileRest(CommandDefinition definition, Map<String, Object> p) {
        String method;
        String path;
        Map<String, Object> query = new LinkedHashMap<>();
        Map<String, Object> body = new LinkedHashMap<>();
        String resource = "/rest" + definition.resource();
        switch (definition.shape()) {
            case RESOURCE_LIST -> {
                method = "GET";
                path = resource;
                addRestWhere(query, p.get("where"));
                addRestProplist(query, p.get("proplist"));
            }
            case RESOURCE_GET -> {
                method = "GET";
                path = resource + "/" + path(required(p, "id"));
                addRestProplist(query, p.get("proplist"));
            }
            case RESOURCE_ADD -> {
                method = "PUT";
                path = resource;
                body.putAll(properties(p));
            }
            case RESOURCE_SET -> {
                method = "PATCH";
                path = resource + "/" + path(required(p, "id"));
                body.putAll(properties(p));
            }
            case RESOURCE_ID_ACTION -> {
                path = resource + "/" + path(required(p, "id"));
                if (definition.action().equals("remove")) {
                    method = "DELETE";
                }
                else {
                    method = "PATCH";
                    body.put("disabled", definition.action().equals("disable"));
                }
            }
            case SINGLETON_PRINT -> {
                method = "GET";
                path = resource;
                addRestProplist(query, p.get("proplist"));
            }
            case ONE_SHOT -> {
                TransportCommandSpec spec = definition.transportCommands().get(RouterTransportType.REST);
                method = spec.method().toUpperCase(java.util.Locale.ROOT);
                path = resolveTemplate(spec.path(), p, true);
                populateOneShot(body, spec, p);
            }
            default -> throw new IllegalArgumentException("Unsupported REST command shape " + definition.shape());
        }
        return new CompiledRouterCommand.Rest(method, path, query, body);
    }

    private static void compileSshOneShot(
            StringBuilder result,
            TransportCommandSpec spec,
            Map<String, Object> parameters
    ) {
        result.append(resolveTemplate(spec.command(), parameters, false));
        appendNamedValues(result, spec, parameters);
        for (String flag : spec.flags()) result.append(' ').append(flag);
        if (spec.proplist()) appendProplistCli(result, parameters.get("proplist"));
    }

    private static void populateOneShot(
            Map<String, Object> target,
            TransportCommandSpec spec,
            Map<String, Object> parameters
    ) {
        spec.parameters().forEach((targetName, sourceName) ->
                target.put(targetName, required(parameters, sourceName)));
        target.putAll(spec.fixed());
        for (String name : spec.passThrough()) {
            if (parameters.containsKey(name)) target.put(name, parameters.get(name));
        }
        for (String flag : spec.flags()) target.put(flag, "");
        if (spec.proplist() && parameters.containsKey("proplist")) {
            target.put(".proplist", parameters.get("proplist"));
        }
    }

    private static void appendNamedValues(
            StringBuilder result,
            TransportCommandSpec spec,
            Map<String, Object> parameters
    ) {
        spec.parameters().forEach((targetName, sourceName) -> result.append(' ').append(targetName)
                .append('=').append(cliValue(required(parameters, sourceName))));
        spec.fixed().forEach((name, value) -> result.append(' ').append(name).append('=').append(cliValue(value)));
        for (String name : spec.passThrough()) {
            if (parameters.containsKey(name)) {
                result.append(' ').append(name).append('=').append(cliValue(parameters.get(name)));
            }
        }
    }

    private static String resolveTemplate(String template, Map<String, Object> parameters, boolean encodePath) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuffer resolved = new StringBuffer();
        while (matcher.find()) {
            Object value = required(parameters, matcher.group(1));
            String replacement = encodePath ? path(value) : cliValue(value);
            matcher.appendReplacement(resolved, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(resolved);
        return resolved.toString();
    }

    private static Map<String, Object> properties(Map<String, Object> parameters) {
        Object value = parameters.get("properties");
        if (!(value instanceof Map<?, ?> map)) throw new IllegalArgumentException("properties must be an object");
        return map.entrySet().stream().collect(Collectors.toMap(
                entry -> String.valueOf(entry.getKey()), Map.Entry::getValue,
                (left, right) -> right, LinkedHashMap::new));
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
        if (value == null || String.valueOf(value).isBlank()) throw new IllegalArgumentException("Missing parameter: " + key);
        return value;
    }

    private static String cliValue(Object value) {
        String text = String.valueOf(value);
        return text.matches("[A-Za-z0-9_.*:/@+,=-]+")
                ? text : '"' + text.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    private static void appendWhere(StringBuilder builder, Object where) {
        if (where instanceof Map<?, ?> map && !map.isEmpty()) {
            builder.append(" where");
            map.forEach((key, value) -> builder.append(' ').append(key).append('=').append(cliValue(value)));
        }
    }

    private static void appendProplistCli(StringBuilder builder, Object proplist) {
        if (proplist != null) builder.append(" proplist=").append(cliValue(proplist));
    }

    private static void addProplist(Map<String, Object> attributes, Object proplist) {
        if (proplist != null) attributes.put(".proplist", proplist);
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
        if (proplist != null) query.put(".proplist", proplist);
    }

    private static String path(Object value) {
        return URLEncoder.encode(String.valueOf(value), StandardCharsets.UTF_8).replace("+", "%20");
    }
}
