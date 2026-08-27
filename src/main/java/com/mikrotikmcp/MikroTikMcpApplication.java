package com.mikrotikmcp;

import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.json.McpJsonDefaults;
import com.mikrotikmcp.router.tools.CommandLibraryTool;
import com.mikrotikmcp.router.tools.RouterExecTool;
import com.mikrotikmcp.router.tools.RouterProfilesTool;
import com.mikrotikmcp.logging.McpLogging;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import java.util.List;
import java.util.Map;

/**
 * Entry point for the process-based MCP server.
 *
 * <p>All protocol traffic uses stdin/stdout. Do not write application logs to
 * stdout because it is reserved for MCP JSON-RPC messages.</p>
 */
public final class MikroTikMcpApplication {

    private MikroTikMcpApplication() {
    }

    public static void main(String[] args) {
        McpLogging.initialize();
        var transportProvider = new StdioServerTransportProvider(McpJsonDefaults.getMapper());
        McpSyncServer server = McpServer.sync(transportProvider)
                .serverInfo("mikrotik-mcp", "0.4.0")
                .capabilities(McpSchema.ServerCapabilities.builder().tools(true).build())
                .toolCall(
                        Tool.builder(
                                        "hello_world",
                                        Map.of(
                                                "type", "object",
                                                "properties", Map.of("name", Map.of("type", "string")),
                                                "required", List.of("name"),
                                                "additionalProperties", false))
                                .description("Returns a friendly greeting for the supplied name.")
                                .build(),
                        (exchange, request) -> {
                            String name = String.valueOf(request.arguments().get("name"));
                            return CallToolResult.builder()
                                    .content(List.of(new McpSchema.TextContent("Hello, " + name + "!")))
                                    .build();
                        })
                .build();

        server.addTool(RouterExecTool.tool());
        server.addTool(RouterProfilesTool.tool());
        server.addTool(CommandLibraryTool.tool());

        Runtime.getRuntime().addShutdownHook(new Thread(server::close));
    }
}
