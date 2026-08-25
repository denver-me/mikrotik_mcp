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
target/mikrotik-mcp-0.1.0-SNAPSHOT-all.jar
```

## Run as an MCP server

The server uses MCP stdio transport. Its stdout is reserved for protocol traffic, so it can be launched directly by an MCP client or agent:

```text
java -jar target/mikrotik-mcp-0.1.0-SNAPSHOT-all.jar
```

It exposes one tool:

- `hello_world` — accepts `{ "name": "Codex" }` and returns `Hello, Codex!`

The MCP server now loads one named router profile from the local SQLite database for each `router_exec` call, compiles the normalized operation, opens the selected SSH, RouterOS API, or REST connection, executes one request, returns the response, and closes the connection. Credentials are not accepted as tool arguments.

## Stateless command execution sample

`src/main/java/com/mikrotikmcp/samples/CommandExecutionSample.java` demonstrates a one-shot `execute_command` tool. Each call starts a new shell process, waits up to 30 seconds, returns the exit code and output, and retains no session state.

The sample is not registered in the default server because it executes arbitrary commands with the MCP process's operating-system privileges. Use it only in a trusted and isolated deployment, and register `CommandExecutionSample.tool()` explicitly when you are ready to accept that risk.

`src/main/java/com/mikrotikmcp/router/RouterExecSample.java` shows the next layer: a `router_exec` tool accepts a `transport`, normalized `operation`, and operation `parameters`:

```json
{
  "transport": "ssh",
  "operation": "interface.list",
  "parameters": {
    "proplist": "name,type,disabled"
  }
}
```

The implementation chooses the transport branch at runtime and returns the compiled request shape. SSH becomes `/interface print proplist=name,type,disabled`, API becomes `/interface/print` with a `.proplist` attribute, and REST becomes `GET /rest/interface?.proplist=name,type,disabled`. The actual network clients can consume these compiled request records when router access is enabled. The default server exposes both `router_exec` and `command_library`; the former compiles but does not open a router connection yet, and the latter lists supported operations and parameters for the agent.

## Credential manager GUI

The project includes a basic Swing CRUD application backed by SQLite:

```text
java -cp target/mikrotik-mcp-0.1.0-SNAPSHOT-all.jar com.mikrotikmcp.credentials.CredentialManagerApplication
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
