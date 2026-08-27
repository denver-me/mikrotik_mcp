package com.mikrotikmcp.router.command;

import com.mikrotikmcp.router.model.CompiledRouterCommand;
import com.mikrotikmcp.router.model.RouterTransportType;
import com.mikrotikmcp.router.model.SurfaceCommand;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class RouterCommandCompilerTest {

    private final RouterCommandCompiler compiler = new RouterCommandCompiler();

    @Test
    void compilesInterfaceListForAllTransports() {
        SurfaceCommand command = new SurfaceCommand(
                "interface.list",
                Map.of("proplist", "name,type", "where", Map.of("disabled", "false")));

        CompiledRouterCommand.Ssh ssh = assertInstanceOf(
                CompiledRouterCommand.Ssh.class,
                compiler.compile(command, RouterTransportType.SSH));
        assertEquals("/interface print where disabled=false proplist=name,type", ssh.command());

        CompiledRouterCommand.Api api = assertInstanceOf(
                CompiledRouterCommand.Api.class,
                compiler.compile(command, RouterTransportType.API));
        assertEquals("/interface/print", api.command());
        assertEquals("name,type", api.attributes().get(".proplist"));
        assertEquals("disabled=false", api.queries().get(0));

        CompiledRouterCommand.Rest rest = assertInstanceOf(
                CompiledRouterCommand.Rest.class,
                compiler.compile(command, RouterTransportType.REST));
        assertEquals("GET", rest.method());
        assertEquals("/rest/interface", rest.path());
        assertEquals("name,type", rest.query().get(".proplist"));
        assertEquals("false", rest.query().get("disabled"));
    }

    @Test
    void compilesInterfaceDisable() {
        SurfaceCommand command = new SurfaceCommand(
                "interface.disable", Map.of("id", "ether1"));

        assertEquals(
                "/interface disable ether1",
                ((CompiledRouterCommand.Ssh) compiler.compile(command, RouterTransportType.SSH)).command());
        assertEquals(
                "true",
                ((CompiledRouterCommand.Api) compiler.compile(command, RouterTransportType.API))
                        .attributes().get("disabled"));
        assertEquals(
                Map.of("disabled", true),
                ((CompiledRouterCommand.Rest) compiler.compile(command, RouterTransportType.REST)).body());
    }
}
