package com.mikrotikmcp.router;

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** MCP discovery tool for the normalized command surface. */
public final class CommandLibrarySample {

    private CommandLibrarySample() {
    }

    public static SyncToolSpecification tool() {
        return SyncToolSpecification.builder()
                .tool(Tool.builder(
                                "command_library",
                                Map.of(
                                        "type", "object",
                                        "properties", Map.of(
                                                "operation", Map.of(
                                                        "type", "string",
                                                        "description", "Optional operation name for details.")),
                                        "additionalProperties", false))
                        .description("Lists or explains normalized RouterOS operations supported by router_exec.")
                        .build())
                .callHandler((exchange, request) -> describe(request))
                .build();
    }

    private static CallToolResult describe(CallToolRequest request) {
        Object requested = request.arguments().get("operation");
        String text;
        if (requested == null || String.valueOf(requested).isBlank()) {
            text = SurfaceCommandDictionary.all().stream()
                    .map(CommandLibrarySample::summary)
                    .collect(Collectors.joining("\n"));
        }
        else {
            CommandDefinition command = SurfaceCommandDictionary.require(String.valueOf(requested));
            text = command.operation() + "\n"
                    + command.description() + "\n"
                    + "mutating=" + command.mutating() + "\n"
                    + "requiredParameters=" + command.requiredParameters() + "\n"
                    + "optionalParameters=" + command.optionalParameters() + "\n"
                    + "transports=" + command.transports();
        }
        return CallToolResult.builder()
                .content(List.of(new McpSchema.TextContent(text)))
                .build();
    }

    private static String summary(CommandDefinition command) {
        return command.operation() + " | mutating=" + command.mutating()
                + " | required=" + command.requiredParameters()
                + " | optional=" + command.optionalParameters();
    }
}
