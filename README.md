# MikroTik MCP

Base Java MCP server for future MikroTik router management.

## Requirements

- Java 17+
- Maven 3.9+

## Build

```text
mvn clean package
```

The agent-ready, self-contained JAR is created at:

```text
target/mikrotik-mcp-0.2.0-SNAPSHOT-all.jar
```

## Run as an MCP server

The server uses MCP stdio transport. Its stdout is reserved for protocol traffic, so it can be launched directly by an MCP client or agent:

```text
java -jar target/mikrotik-mcp-0.2.0-SNAPSHOT-all.jar
```

It exposes these tools:

- `hello_world` — accepts `{ "name": "Codex" }` and returns `Hello, Codex!`
- `router_profiles` — lists profile names and non-secret connection metadata.
- `command_library` — lists normalized commands or explains one command's required and optional parameters.
- `router_exec` — executes a normalized command through SSH, RouterOS API, or REST using a named profile.

The MCP server now loads one named router profile from the local SQLite database for each `router_exec` call, compiles the normalized operation, opens the selected SSH, RouterOS API, or REST connection, executes one request, returns the response, and closes the connection. Credentials are not accepted as tool arguments.

## Stateless command execution sample

`src/main/java/com/mikrotikmcp/samples/CommandExecutionSample.java` demonstrates a one-shot `execute_command` tool. Each call starts a new shell process, waits up to 30 seconds, returns the exit code and output, and retains no session state.

The sample is not registered in the default server because it executes arbitrary commands with the MCP process's operating-system privileges. Use it only in a trusted and isolated deployment, and register `CommandExecutionSample.tool()` explicitly when you are ready to accept that risk.

`router_exec` accepts a profile name, transport, normalized operation, and operation parameters:

```json
{
  "profile": "core-router",
  "transport": "ssh",
  "operation": "interface.list",
  "parameters": {
    "proplist": "name,type,disabled"
  }
}
```

The implementation chooses the transport at runtime, compiles the operation, opens one connection, executes it, returns the RouterOS response, and closes the connection. SSH becomes `/interface print proplist=name,type,disabled`, API becomes `/interface/print` with a `.proplist` attribute, and REST becomes `GET /rest/interface?.proplist=name,type,disabled`.

## Diagnostics

Diagnostics use the same normalized `router_exec` surface as configuration operations. The command library includes:

- Reachability: `tool.ping`, `tool.arp-ping`, `tool.traceroute`, `tool.dns.resolve`.
- Layer 2/neighbor state: `ip.arp.list`, `ip.arp.get`, `ipv6.neighbor.list`, `ip.neighbor.list`, `interface.bridge.host.list`, `ip.dhcp-server.lease.list`.
- Interface health: `interface.ethernet.monitor`, `interface.traffic.monitor`, and the explicitly mutating `interface.ethernet.cable-test`.
- Routing and sessions: `ip.route.list`, `ip.route.get`, `routing.rule.list`, `routing.bgp.session.list`, `routing.ospf.neighbor.list`.
- Traffic and resolver state: `ip.firewall.connection.list`, `ip.dns.status`, `ip.dns.cache.list`, `ip.dns.cache.all.list`.
- Router health: `system.resource`, `system.health`, `system.routerboard`, `system.package.list`, `system.history.list`, and `log.list`.

Ping defaults to four packets and traceroute defaults to three probes. Count and numeric network parameters are range checked before connecting. Continuous streaming diagnostics such as Torch, packet sniffer quick mode, and bandwidth-test are intentionally excluded from this stateless one-shot surface because they require a session lifecycle or can create disruptive load.

Example native ping:

```json
{
  "profile": "core-router",
  "transport": "api",
  "operation": "tool.ping",
  "parameters": {
    "address": "1.1.1.1",
    "count": 4,
    "routing-table": "main"
  }
}
```

## Credential manager GUI

The project includes a basic Swing CRUD application backed by SQLite:

```text
java -cp target/mikrotik-mcp-0.2.0-SNAPSHOT-all.jar com.mikrotikmcp.credentials.CredentialManagerApplication
```

On Windows, the database is stored at `%APPDATA%\MikroTikMcp\credentials.db`.

The GUI stores router profile details, transport, port, username, password or SSH key path, key passphrase, and TLS verification preference. For this initial version, secret fields are stored in the SQLite file as ordinary application data. Protect the database file and do not use this version on a shared or untrusted Windows account; encrypted credential storage should be added before production use.

## Logging

The MCP process writes rotating diagnostic logs to `%APPDATA%\MikroTikMcp\logs\mikrotik-mcp-0.log`. Logs include profile name, transport, operation, duration, and sanitized error messages; passwords, key passphrases, and command parameters are not logged.

SSH key authentication uses the configured private-key path. SSH server host-key verification remains enabled by the SSH library; configure the router's host key in the user's normal SSH known-hosts configuration before using key-based SSH in production.

## Windows installer

On a Windows machine with Java 17+ and Maven installed:

```powershell
.\scripts\build-installer.ps1
```

The script uses `jpackage` to create an `.exe` installer under `target\installer`. The installed application contains two launchers:

- `MikroTik MCP Credential Manager.exe` — the Swing credential-management GUI.
- `MikroTik MCP Server.exe` — the console/stdin/stdout MCP server launcher for MCP clients such as Codex.

Configure Codex with the full path to the second launcher after installation. The installer does not need to modify `PATH`; an explicit launcher path is more reliable for MCP clients. The default system-wide installation path is normally under `C:\Program Files\MikroTik MCP Credential Manager\`.

For Windows `.exe` packaging, `jpackage` also requires the WiX Toolset. Install WiX 5 from [wixtoolset.org](https://wixtoolset.org/) and ensure `wix.exe` is on `PATH`. The installer script pins the required UI and Util extensions to WiX 5.0.2 and removes only conflicting damaged 7.0.0 entries from the global WiX extension cache.
