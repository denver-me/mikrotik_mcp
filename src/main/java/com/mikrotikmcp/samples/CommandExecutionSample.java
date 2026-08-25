package com.mikrotikmcp.samples;

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.Tool;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Opt-in example of a stateless, one-shot command executor.
 *
 * <p>This class is intentionally not registered by the default server. Register
 * {@link #tool()} only in a trusted, isolated deployment. The command is passed
 * through the platform shell and therefore has the same privileges as the MCP
 * process.</p>
 */
public final class CommandExecutionSample {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private CommandExecutionSample() {
    }

    /**
     * Creates an MCP tool definition for one-shot command execution.
     */
    public static SyncToolSpecification tool() {
        return SyncToolSpecification.builder()
                .tool(Tool.builder(
                                "execute_command",
                                Map.of(
                                        "type", "object",
                                        "properties", Map.of(
                                                "command", Map.of(
                                                        "type", "string",
                                                        "description", "Command to execute once on the MCP host.")),
                                        "required", List.of("command"),
                                        "additionalProperties", false))
                        .description("Executes one command and returns its exit code and combined output.")
                        .build())
                .callHandler((exchange, request) -> executeToolRequest(request))
                .build();
    }

    /**
     * Executes exactly one shell command. No session, credentials, or process
     * handle is retained after this method returns.
     */
    public static CommandResult execute(String command) throws IOException, InterruptedException {
        if (command == null || command.isBlank()) {
            throw new IllegalArgumentException("command must not be blank");
        }

        Process process = new ProcessBuilder(shellCommand(command))
                .redirectErrorStream(true)
                .start();

        boolean finished = process.waitFor(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            process.waitFor(5, TimeUnit.SECONDS);
            return new CommandResult(-1, "Command timed out after " + TIMEOUT.toSeconds() + " seconds.");
        }

        String output = new String(process.getInputStream().readAllBytes());
        return new CommandResult(process.exitValue(), output);
    }


    private static CallToolResult executeToolRequest(CallToolRequest request) {
        String command = String.valueOf(request.arguments().get("command"));
        try {
            CommandResult result = execute(command);
            return CallToolResult.builder()
                    .content(List.of(new McpSchema.TextContent(
                            "exitCode=" + result.exitCode() + "\n" + result.output())))
                    .isError(result.exitCode() != 0)
                    .build();
        }
        catch (Exception exception) {
            return CallToolResult.builder()
                    .content(List.of(new McpSchema.TextContent(String.valueOf(exception.getMessage()))))
                    .isError(true)
                    .build();
        }
    }

    private static List<String> shellCommand(String command) {
        if (System.getProperty("os.name").toLowerCase().contains("win")) {
            return List.of("cmd.exe", "/d", "/s", "/c", command);
        }
        return List.of("/bin/sh", "-c", command);
    }

    public record CommandResult(int exitCode, String output) {
    }
}
