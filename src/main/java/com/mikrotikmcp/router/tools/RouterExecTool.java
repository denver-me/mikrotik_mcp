package com.mikrotikmcp.router.tools;

import com.mikrotikmcp.router.model.SurfaceCommand;
import com.mikrotikmcp.router.execution.RouterExecutionResult;
import com.mikrotikmcp.router.execution.RouterExecutionService;

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import java.util.List;
import java.util.Map;

/** Agent-facing normalized execution tool; transport selection remains internal. */
public final class RouterExecTool {
    private static final RouterExecutionService EXECUTION_SERVICE = new RouterExecutionService();

    private RouterExecTool() {
    }

    public static SyncToolSpecification tool() {
        return SyncToolSpecification.builder()
                .tool(Tool.builder(
                                "router_exec",
                                Map.of(
                                        "type", "object",
                                        "properties", Map.of(
                                                "profile", Map.of(
                                                        "type", "string",
                                                        "description", "Credential profile name from the local SQLite database."),
                                                "operation", Map.of(
                                                        "type", "string",
                                                        "description", "Normalized operation, for example interface.list."),
                                                "parameters", Map.of(
                                                        "type", "object",
                                                        "description", "Arguments for the normalized operation.")),
                                        "required", List.of("profile", "operation"),
                                        "additionalProperties", false))
                        .description("Executes one normalized RouterOS operation using automatic internal transport selection. Read-only operations may safely fall back; mutating operations are attempted once.")
                        .build())
                .callHandler((exchange, request) -> execute(request))
                .build();
    }

    private static CallToolResult execute(CallToolRequest request) {
        String profile = String.valueOf(request.arguments().get("profile"));
        String operation = String.valueOf(request.arguments().get("operation"));
        Object rawParameters = request.arguments().get("parameters");
        Map<String, Object> parameters = rawParameters instanceof Map<?, ?> map
                ? map.entrySet().stream().collect(java.util.stream.Collectors.toMap(
                        entry -> String.valueOf(entry.getKey()),
                        entry -> entry.getValue()))
                : Map.of();

        try {
            RouterExecutionResult result = EXECUTION_SERVICE.execute(
                    profile, new SurfaceCommand(operation, parameters));
            return CallToolResult.builder()
                    .content(List.of(new McpSchema.TextContent(result.asText())))
                    .isError(!result.success())
                    .build();
        }
        catch (Exception exception) {
            return error(String.valueOf(exception.getMessage()));
        }
    }

    private static CallToolResult error(String message) {
        return CallToolResult.builder()
                .content(List.of(new McpSchema.TextContent(message)))
                .isError(true)
                .build();
    }
}
