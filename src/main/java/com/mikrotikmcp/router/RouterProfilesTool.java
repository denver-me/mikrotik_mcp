package com.mikrotikmcp.router;

import com.mikrotikmcp.credentials.CredentialDatabase;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import java.util.List;
import java.util.Map;

/** Lists profile metadata without exposing any credential material. */
public final class RouterProfilesTool {
    private RouterProfilesTool() {
    }

    public static SyncToolSpecification tool() {
        return SyncToolSpecification.builder()
                .tool(Tool.builder(
                                "router_profiles",
                                Map.of("type", "object", "properties", Map.of(),
                                        "additionalProperties", false))
                        .description("Lists configured router profile names and connection metadata without secrets.")
                        .build())
                .callHandler((exchange, request) -> {
                    try (CredentialDatabase database = CredentialDatabase.openDefault()) {
                        List<String> profiles = database.findAll().stream()
                                .map(profile -> profile.name() + " host=" + profile.host()
                                        + " transport=" + profile.transport() + " port=" + profile.port())
                                .toList();
                        return CallToolResult.builder()
                                .content(List.of(new McpSchema.TextContent(
                                        profiles.isEmpty() ? "No router profiles configured." : String.join("\n", profiles))))
                                .build();
                    }
                    catch (Exception exception) {
                        return CallToolResult.builder()
                                .content(List.of(new McpSchema.TextContent("Could not read router profiles: "
                                        + exception.getMessage())))
                                .isError(true)
                                .build();
                    }
                })
                .build();
    }
}
