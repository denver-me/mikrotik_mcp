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

The future router profile and GUI work can be added behind this same MCP server without changing the agent launch contract. Credentials should be stored in a secure application-managed store when that layer is introduced; they should not be passed as tool arguments.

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

## Windows installer

On a Windows machine with Java 17+ and Maven installed:

```powershell
.\scripts\build-installer.ps1
```

The script uses `jpackage` to create an `.exe` installer under `target\installer`. `jpackage` is part of the JDK and creates a self-contained Windows application bundle for the GUI.
