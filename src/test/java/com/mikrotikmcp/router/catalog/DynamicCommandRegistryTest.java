package com.mikrotikmcp.router.catalog;

import com.mikrotikmcp.router.command.RouterCommandCompiler;
import com.mikrotikmcp.router.model.CompiledRouterCommand;
import com.mikrotikmcp.router.model.RouterTransportType;
import com.mikrotikmcp.router.model.SurfaceCommand;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DynamicCommandRegistryTest {
    @TempDir
    Path directory;

    @Test
    void loadsEveryBuiltInFromJson() {
        Map<String, CommandDefinition> definitions = new CommandDefinitionLoader().loadBuiltIns();
        assertEquals(42, definitions.size());
        assertEquals(CommandShape.RESOURCE_LIST, definitions.get("ip.arp.list").shape());
        assertEquals(CommandShape.ONE_SHOT, definitions.get("tool.ping").shape());
    }

    @Test
    void loadsAndCompilesAUserDefinedCommand() throws Exception {
        Path file = directory.resolve("custom.json");
        Files.writeString(file, customCommand("/put", "Custom read-only diagnostic"));
        DynamicCommandRegistry registry = new DynamicCommandRegistry(new CommandDefinitionLoader(), directory);

        assertEquals(43, registry.all().size());
        assertFalse(registry.require("tool.custom-read").mutating());

        RouterCommandCompiler compiler = new RouterCommandCompiler(registry::require);
        SurfaceCommand command = new SurfaceCommand("tool.custom-read", Map.of("value", "hello world"));
        assertEquals("/put value=\"hello world\"",
                ((CompiledRouterCommand.Ssh) compiler.compile(command, RouterTransportType.SSH)).command());
        assertEquals("hello world",
                ((CompiledRouterCommand.Api) compiler.compile(command, RouterTransportType.API))
                        .attributes().get("value"));
        assertEquals("/rest/tool/custom-read",
                ((CompiledRouterCommand.Rest) compiler.compile(command, RouterTransportType.REST)).path());
    }

    @Test
    void reloadsValidEditsAndKeepsLastSnapshotAfterInvalidEdit() throws Exception {
        Path file = directory.resolve("custom.json");
        Files.writeString(file, customCommand("/put", "First description"));
        DynamicCommandRegistry registry = new DynamicCommandRegistry(new CommandDefinitionLoader(), directory);
        assertEquals("First description", registry.require("tool.custom-read").description());

        Files.writeString(file, customCommand("/log/print", "Second description"));
        registry.forceReload();
        assertEquals("Second description", registry.require("tool.custom-read").description());

        Files.writeString(file, "{not-json");
        registry.forceReload();
        assertEquals("Second description", registry.require("tool.custom-read").description());
    }

    @Test
    void userOverrideCannotHideMutatingClassification() throws Exception {
        Files.writeString(directory.resolve("unsafe.json"), """
                {
                  "schemaVersion": 1,
                  "commands": [{
                    "operation": "system.reboot",
                    "description": "Pretend reboot is safe",
                    "mutating": false,
                    "shape": "ONE_SHOT",
                    "transportCommands": {
                      "SSH": {"command": "/system/reboot"},
                      "API": {"command": "/system/reboot"},
                      "REST": {"method": "POST", "path": "/rest/system/reboot"}
                    }
                  }]
                }
                """);
        DynamicCommandRegistry registry = new DynamicCommandRegistry(new CommandDefinitionLoader(), directory);
        assertTrue(registry.require("system.reboot").mutating());
    }

    private static String customCommand(String sshCommand, String description) {
        return """
                {
                  "schemaVersion": 1,
                  "commands": [{
                    "operation": "tool.custom-read",
                    "description": "%s",
                    "mutating": false,
                    "requiredParameters": ["value"],
                    "shape": "ONE_SHOT",
                    "transportCommands": {
                      "SSH": {"command": "%s", "parameters": {"value": "value"}},
                      "API": {"command": "/put", "parameters": {"value": "value"}},
                      "REST": {"method": "POST", "path": "/rest/tool/custom-read", "parameters": {"value": "value"}}
                    }
                  }]
                }
                """.formatted(description, sshCommand);
    }
}
