package com.mikrotikmcp.logging;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/** File logging for the stdio MCP process; never logs protocol data to stdout. */
public final class McpLogging {
    private static volatile boolean initialized;

    private McpLogging() {
    }

    public static synchronized void initialize() {
        if (initialized) return;
        try {
            String appData = System.getenv("APPDATA");
            Path base = appData == null || appData.isBlank()
                    ? Path.of(System.getProperty("user.home"), ".mikrotik-mcp")
                    : Path.of(appData, "MikroTikMcp");
            Files.createDirectories(base.resolve("logs"));
            FileHandler handler = new FileHandler(
                    base.resolve("logs").resolve("mikrotik-mcp-%g.log").toString(),
                    2_000_000, 3, true);
            handler.setFormatter(new SimpleFormatter());
            Logger root = Logger.getLogger("");
            root.addHandler(handler);
            root.setLevel(Level.INFO);
            initialized = true;
            Logger.getLogger(McpLogging.class.getName()).info("MikroTik MCP logging initialized");
        }
        catch (IOException | SecurityException exception) {
            // Stdio is reserved for MCP. A logging failure must not corrupt the protocol stream.
            initialized = true;
        }
    }
}
