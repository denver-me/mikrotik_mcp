package com.mikrotikmcp.router.tools;

import com.mikrotikmcp.router.catalog.CommandDefinition;
import com.mikrotikmcp.router.catalog.SurfaceCommandDictionary;

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** MCP discovery tool for the normalized command surface. */
public final class CommandLibraryTool {

    private CommandLibraryTool() {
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
                                                        "description", "Optional operation name for details."),
                                                "reload", Map.of(
                                                        "type", "boolean",
                                                        "description", "Reload user JSON command definitions before reading the library.")),
                                        "additionalProperties", false))
                        .description("Lists, reloads, or explains JSON-defined RouterOS operations supported by router_exec.")
                        .build())
                .callHandler((exchange, request) -> describe(request))
                .build();
    }

    private static CallToolResult describe(CallToolRequest request) {
        if (Boolean.TRUE.equals(request.arguments().get("reload"))) SurfaceCommandDictionary.reload();
        Object requested = request.arguments().get("operation");
        String text;
        if (requested == null || String.valueOf(requested).isBlank()) {
            text = "userCatalogDirectory=" + SurfaceCommandDictionary.userDirectory() + "\n"
                    + SurfaceCommandDictionary.all().stream()
                    .map(CommandLibraryTool::summary)
                    .collect(Collectors.joining("\n"));
        }
        else {
            CommandDefinition command = SurfaceCommandDictionary.require(String.valueOf(requested));
            text = command.operation() + "\n"
                    + command.description() + "\n"
                    + "mutating=" + command.mutating() + "\n"
                    + "shape=" + command.shape() + "\n"
                    + "requiredParameters=" + command.requiredParameters() + "\n"
                    + "optionalParameters=" + command.optionalParameters();
        }
        return CallToolResult.builder()
                .content(List.of(new McpSchema.TextContent(text)))
                .build();
    }

    private static String summary(CommandDefinition command) {
        return command.operation() + " | mutating=" + command.mutating()
                + " | shape=" + command.shape()
                + " | required=" + command.requiredParameters()
                + " | optional=" + command.optionalParameters();
    }
}
