package com.mikrotikmcp.router;

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Opt-in example showing transport selection at tool-call time.
 */
public final class RouterExecSample {
    private static final RouterExecutionService EXECUTION_SERVICE = new RouterExecutionService();

    private RouterExecSample() {
    }

    /**
     * Creates a router_exec MCP tool with a transport parameter.
     *
     * <p>The transport value is deliberately interpreted in the tool
     * implementation, so the MCP server does not need to swap interfaces or
     * rebuild anything when a call selects a different transport.</p>
     */
    public static SyncToolSpecification tool() {
        return SyncToolSpecification.builder()
                .tool(Tool.builder(
                                "router_exec",
                                Map.of(
                                        "type", "object",
                                        "properties", Map.of(
                                                "transport", Map.of(
                                                        "type", "string",
                                                        "enum", List.of("ssh", "api", "rest")),
                                                "profile", Map.of(
                                                        "type", "string",
                                                        "description", "Credential profile name from the local SQLite database."),
                                                "operation", Map.of(
                                                        "type", "string",
                                                        "description", "Normalized operation, for example interface.list."),
                                                "parameters", Map.of(
                                                        "type", "object",
                                                        "description", "Arguments for the normalized operation.")),
                                        "required", List.of("transport", "profile", "operation"),
                                        "additionalProperties", false))
                        .description("Executes one normalized RouterOS operation using one named local credential profile and the selected transport.")
                        .build())
                .callHandler((exchange, request) -> execute(request))
                .build();
    }

    private static CallToolResult execute(CallToolRequest request) {
        String transportValue = String.valueOf(request.arguments().get("transport"));
        String profile = String.valueOf(request.arguments().get("profile"));
        String operation = String.valueOf(request.arguments().get("operation"));
        Object rawParameters = request.arguments().get("parameters");
        Map<String, Object> parameters = rawParameters instanceof Map<?, ?> map
                ? map.entrySet().stream().collect(java.util.stream.Collectors.toMap(
                        entry -> String.valueOf(entry.getKey()),
                        entry -> entry.getValue()))
                : Map.of();

        RouterTransportType transport;
        try {
            transport = RouterTransportType.valueOf(transportValue.toUpperCase(Locale.ROOT));
        }
        catch (IllegalArgumentException exception) {
            return error("transport must be one of: ssh, api, rest");
        }

        try {
            RouterExecutionResult result = EXECUTION_SERVICE.execute(
                    profile, new SurfaceCommand(operation, parameters), transport);
            return CallToolResult.builder()
                    .content(List.of(new McpSchema.TextContent(result.asText())))
                    .isError(!result.success())
                    .build();
        }
        catch (Exception exception) {
            return error(String.valueOf(exception.getMessage()));
        }
    }

    private static CallToolResult compiled(CompiledRouterCommand command) {
        String text;
        if (command instanceof CompiledRouterCommand.Ssh ssh) {
            text = "transport=ssh\ncommand=" + ssh.command();
        }
        else if (command instanceof CompiledRouterCommand.Api api) {
            text = "transport=api\ncommand=" + api.command()
                    + "\nattributes=" + api.attributes()
                    + "\nqueries=" + api.queries();
        }
        else if (command instanceof CompiledRouterCommand.Rest rest) {
            text = "transport=rest\nmethod=" + rest.method()
                    + "\npath=" + rest.path()
                    + "\nquery=" + rest.query()
                    + "\nbody=" + rest.body();
        }
        else {
            throw new IllegalArgumentException("Unknown compiled command type");
        }
        return CallToolResult.builder()
                .content(List.of(new McpSchema.TextContent(text)))
                .build();
    }

    private static CallToolResult error(String message) {
        return CallToolResult.builder()
                .content(List.of(new McpSchema.TextContent(message)))
                .isError(true)
                .build();
    }
}
