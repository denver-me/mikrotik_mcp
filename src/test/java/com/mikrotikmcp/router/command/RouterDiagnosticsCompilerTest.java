package com.mikrotikmcp.router.command;

import com.mikrotikmcp.router.catalog.SurfaceCommandDictionary;
import com.mikrotikmcp.router.model.CompiledRouterCommand;
import com.mikrotikmcp.router.model.RouterTransportType;
import com.mikrotikmcp.router.model.SurfaceCommand;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouterDiagnosticsCompilerTest {
    private final RouterCommandCompiler compiler = new RouterCommandCompiler();

    @Test
    void compilesArpListAcrossEveryTransport() {
        SurfaceCommand command = new SurfaceCommand("ip.arp.list",
                Map.of("where", Map.of("interface", "bridge"),
                        "proplist", "address,mac-address,interface,status"));

        CompiledRouterCommand.Ssh ssh = (CompiledRouterCommand.Ssh) compiler.compile(command, RouterTransportType.SSH);
        assertEquals("/ip/arp print where interface=bridge proplist=address,mac-address,interface,status",
                ssh.command());

        CompiledRouterCommand.Api api = (CompiledRouterCommand.Api) compiler.compile(command, RouterTransportType.API);
        assertEquals("/ip/arp/print", api.command());
        assertEquals("interface=bridge", api.queries().get(0));

        CompiledRouterCommand.Rest rest = (CompiledRouterCommand.Rest) compiler.compile(command, RouterTransportType.REST);
        assertEquals("GET", rest.method());
        assertEquals("/rest/ip/arp", rest.path());
        assertEquals("bridge", rest.query().get("interface"));
    }

    @Test
    void pingIsBoundedAndSupportsNativeRouterOptions() {
        SurfaceCommand command = new SurfaceCommand("tool.ping", Map.of(
                "address", "1.1.1.1", "interface", "ether1", "routing-table", "main", "dscp", 46));

        CompiledRouterCommand.Ssh ssh = (CompiledRouterCommand.Ssh) compiler.compile(command, RouterTransportType.SSH);
        assertTrue(ssh.command().startsWith("/ping address=1.1.1.1"));
        assertTrue(ssh.command().contains("count=4"));
        assertTrue(ssh.command().contains("interface=ether1"));
        assertTrue(ssh.command().contains("routing-table=main"));
        assertTrue(ssh.command().contains("dscp=46"));

        CompiledRouterCommand.Api api = (CompiledRouterCommand.Api) compiler.compile(command, RouterTransportType.API);
        assertEquals("/ping", api.command());
        assertEquals(4, api.attributes().get("count"));
        assertEquals("ether1", api.attributes().get("interface"));

        CompiledRouterCommand.Rest rest = (CompiledRouterCommand.Rest) compiler.compile(command, RouterTransportType.REST);
        assertEquals("POST", rest.method());
        assertEquals("/rest/ping", rest.path());
        assertEquals(4, rest.body().get("count"));
    }

    @Test
    void compilesArpPingAndTraceroute() {
        CompiledRouterCommand.Api arp = (CompiledRouterCommand.Api) compiler.compile(
                new SurfaceCommand("tool.arp-ping", Map.of("address", "192.0.2.1", "count", 2)),
                RouterTransportType.API);
        assertEquals("yes", arp.attributes().get("arp-ping"));
        assertEquals(2, arp.attributes().get("count"));

        SurfaceCommand trace = new SurfaceCommand("tool.traceroute", Map.of(
                "address", "example.com", "max-hops", 20, "protocol", "icmp", "use-dns", "yes"));
        CompiledRouterCommand.Ssh ssh = (CompiledRouterCommand.Ssh) compiler.compile(trace, RouterTransportType.SSH);
        assertTrue(ssh.command().startsWith("/tool/traceroute address=example.com"));
        assertTrue(ssh.command().contains("max-hops=20"));
        assertTrue(ssh.command().contains("count=3"));

        CompiledRouterCommand.Rest rest = (CompiledRouterCommand.Rest) compiler.compile(trace, RouterTransportType.REST);
        assertEquals("/rest/tool/traceroute", rest.path());
        assertEquals(3, rest.body().get("count"));
    }

    @Test
    void compilesDnsAndInterfaceDiagnostics() {
        SurfaceCommand resolve = new SurfaceCommand("tool.dns.resolve",
                Map.of("name", "router.example", "server", "1.1.1.1", "type", "A"));
        assertEquals("/resolve domain-name=router.example server=1.1.1.1 type=A",
                ((CompiledRouterCommand.Ssh) compiler.compile(resolve, RouterTransportType.SSH)).command());
        assertEquals("router.example",
                ((CompiledRouterCommand.Api) compiler.compile(resolve, RouterTransportType.API))
                        .attributes().get("domain-name"));

        SurfaceCommand monitor = new SurfaceCommand("interface.ethernet.monitor",
                Map.of("interface", "ether1", "proplist", "status,rate,full-duplex"));
        CompiledRouterCommand.Api api = (CompiledRouterCommand.Api) compiler.compile(monitor, RouterTransportType.API);
        assertEquals("/interface/ethernet/monitor", api.command());
        assertTrue(api.attributes().containsKey("once"));
        assertEquals("ether1", api.attributes().get("numbers"));

        CompiledRouterCommand.Rest rest = (CompiledRouterCommand.Rest) compiler.compile(monitor, RouterTransportType.REST);
        assertEquals("POST", rest.method());
        assertEquals("/rest/interface/ethernet/monitor", rest.path());
    }

    @Test
    void compilesDiagnosticInventoryPaths() {
        assertEquals("/ip/firewall/connection/print",
                ((CompiledRouterCommand.Api) compiler.compile(
                        new SurfaceCommand("ip.firewall.connection.list", Map.of()), RouterTransportType.API)).command());
        assertEquals("/rest/ip/dns/cache/all",
                ((CompiledRouterCommand.Rest) compiler.compile(
                        new SurfaceCommand("ip.dns.cache.all.list", Map.of()), RouterTransportType.REST)).path());
        assertEquals("/system/health print",
                ((CompiledRouterCommand.Ssh) compiler.compile(
                        new SurfaceCommand("system.health", Map.of()), RouterTransportType.SSH)).command());
        assertEquals("/rest/system/routerboard",
                ((CompiledRouterCommand.Rest) compiler.compile(
                        new SurfaceCommand("system.routerboard", Map.of()), RouterTransportType.REST)).path());
    }

    @Test
    void rejectsMissingUnknownAndUnboundedParametersBeforeConnecting() {
        assertThrows(IllegalArgumentException.class, () -> compiler.compile(
                new SurfaceCommand("tool.ping", Map.of()), RouterTransportType.SSH));
        assertThrows(IllegalArgumentException.class, () -> compiler.compile(
                new SurfaceCommand("tool.ping", Map.of("address", "1.1.1.1", "count", 101)),
                RouterTransportType.API));
        assertThrows(IllegalArgumentException.class, () -> compiler.compile(
                new SurfaceCommand("ip.arp.list", Map.of("typo", "value")), RouterTransportType.REST));
        assertThrows(IllegalArgumentException.class, () -> compiler.compile(
                new SurfaceCommand("ip.arp.list", Map.of("where", "interface=ether1")), RouterTransportType.SSH));
    }

    @Test
    void dictionaryMarksCableTestAsMutatingAndDiagnosticsAsReadOnly() {
        assertTrue(SurfaceCommandDictionary.require("interface.ethernet.cable-test").mutating());
        assertFalse(SurfaceCommandDictionary.require("tool.ping").mutating());
        assertTrue(SurfaceCommandDictionary.require("tool.traceroute").requiredParameters().contains("address"));
    }
}
