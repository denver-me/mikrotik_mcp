package com.mikrotikmcp.credentials;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Basic SQLite persistence for local router profiles and credentials. */
public final class CredentialDatabase implements AutoCloseable {
    private static final int SCHEMA_VERSION = 2;
    private static final String COLUMNS = "id, name, host, username, auth_type, password, "
            + "private_key_path, private_key_passphrase, verify_tls, "
            + "api_enabled, api_port, api_tls, rest_enabled, rest_port, rest_tls, ssh_enabled, ssh_port";

    private final Connection connection;

    public CredentialDatabase(Path databasePath) throws SQLException, IOException {
        Path parent = databasePath.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        connection = DriverManager.getConnection("jdbc:sqlite:" + databasePath.toAbsolutePath());
        initialize();
    }

    public static CredentialDatabase openDefault() throws SQLException, IOException {
        String appData = System.getenv("APPDATA");
        Path base = appData == null || appData.isBlank()
                ? Path.of(System.getProperty("user.home"), ".mikrotik-mcp")
                : Path.of(appData, "MikroTikMcp");
        return new CredentialDatabase(base.resolve("credentials.db"));
    }

    public List<CredentialRecord> findAll() throws SQLException {
        List<CredentialRecord> records = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT " + COLUMNS + " FROM router_credentials ORDER BY name");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) records.add(read(result));
        }
        return records;
    }

    public CredentialRecord findByName(String name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT " + COLUMNS + " FROM router_credentials WHERE name=?")) {
            statement.setString(1, name);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? read(result) : null;
            }
        }
    }

    public void save(CredentialRecord record) throws SQLException {
        if (record.id() == null) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO router_credentials "
                            + "(name, host, transport, port, username, auth_type, password, "
                            + "private_key_path, private_key_passphrase, verify_tls, "
                            + "api_enabled, api_port, api_tls, rest_enabled, rest_port, rest_tls, "
                            + "ssh_enabled, ssh_port) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                bind(statement, record, false);
                statement.executeUpdate();
            }
        }
        else {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE router_credentials SET name=?, host=?, transport=?, port=?, username=?, "
                            + "auth_type=?, password=?, private_key_path=?, private_key_passphrase=?, "
                            + "verify_tls=?, api_enabled=?, api_port=?, api_tls=?, rest_enabled=?, "
                            + "rest_port=?, rest_tls=?, ssh_enabled=?, ssh_port=? WHERE id=?")) {
                bind(statement, record, true);
                statement.executeUpdate();
            }
        }
    }

    public void delete(long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM router_credentials WHERE id=?")) {
            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }

    private void initialize() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("PRAGMA busy_timeout = 5000");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS router_credentials ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "name TEXT NOT NULL UNIQUE,"
                    + "host TEXT NOT NULL,"
                    + "transport TEXT NOT NULL,"
                    + "port INTEGER NOT NULL,"
                    + "username TEXT NOT NULL,"
                    + "auth_type TEXT NOT NULL,"
                    + "password TEXT,"
                    + "private_key_path TEXT,"
                    + "private_key_passphrase TEXT,"
                    + "verify_tls INTEGER NOT NULL DEFAULT 1,"
                    + "api_enabled INTEGER NOT NULL DEFAULT 1,"
                    + "api_port INTEGER NOT NULL DEFAULT 8728,"
                    + "api_tls INTEGER NOT NULL DEFAULT 0,"
                    + "rest_enabled INTEGER NOT NULL DEFAULT 1,"
                    + "rest_port INTEGER NOT NULL DEFAULT 80,"
                    + "rest_tls INTEGER NOT NULL DEFAULT 0,"
                    + "ssh_enabled INTEGER NOT NULL DEFAULT 1,"
                    + "ssh_port INTEGER NOT NULL DEFAULT 22"
                    + ")");
        }
        migrate();
    }

    private void migrate() throws SQLException {
        int version;
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA user_version")) {
            version = result.next() ? result.getInt(1) : 0;
        }
        if (version >= SCHEMA_VERSION) return;

        Set<String> columns = tableColumns();
        addColumn(columns, "api_enabled", "INTEGER NOT NULL DEFAULT 1");
        addColumn(columns, "api_port", "INTEGER NOT NULL DEFAULT 8728");
        addColumn(columns, "api_tls", "INTEGER NOT NULL DEFAULT 0");
        addColumn(columns, "rest_enabled", "INTEGER NOT NULL DEFAULT 1");
        addColumn(columns, "rest_port", "INTEGER NOT NULL DEFAULT 80");
        addColumn(columns, "rest_tls", "INTEGER NOT NULL DEFAULT 0");
        addColumn(columns, "ssh_enabled", "INTEGER NOT NULL DEFAULT 1");
        addColumn(columns, "ssh_port", "INTEGER NOT NULL DEFAULT 22");

        // Preserve the old endpoint in its matching transport while enabling
        // automatic fallback to conventional ports for the other transports.
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE router_credentials SET ssh_port=port WHERE UPPER(transport)='SSH'");
            statement.executeUpdate("UPDATE router_credentials SET api_port=port, "
                    + "api_tls=CASE WHEN port=8729 THEN 1 ELSE 0 END WHERE UPPER(transport)='API'");
            statement.executeUpdate("UPDATE router_credentials SET rest_port=port, "
                    + "rest_tls=CASE WHEN port=80 THEN 0 ELSE 1 END WHERE UPPER(transport)='REST'");
            statement.executeUpdate("PRAGMA user_version = " + SCHEMA_VERSION);
        }
    }

    private Set<String> tableColumns() throws SQLException {
        Set<String> columns = new HashSet<>();
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA table_info(router_credentials)")) {
            while (result.next()) columns.add(result.getString("name"));
        }
        return columns;
    }

    private void addColumn(Set<String> columns, String name, String definition) throws SQLException {
        if (columns.contains(name)) return;
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("ALTER TABLE router_credentials ADD COLUMN " + name + " " + definition);
        }
        columns.add(name);
    }

    private static CredentialRecord read(ResultSet result) throws SQLException {
        return new CredentialRecord(
                result.getLong("id"), result.getString("name"), result.getString("host"),
                result.getString("username"), result.getString("auth_type"), result.getString("password"),
                result.getString("private_key_path"), result.getString("private_key_passphrase"),
                result.getBoolean("verify_tls"),
                result.getBoolean("api_enabled"), result.getInt("api_port"), result.getBoolean("api_tls"),
                result.getBoolean("rest_enabled"), result.getInt("rest_port"), result.getBoolean("rest_tls"),
                result.getBoolean("ssh_enabled"), result.getInt("ssh_port"));
    }

    private static void bind(PreparedStatement statement, CredentialRecord record, boolean update)
            throws SQLException {
        statement.setString(1, record.name());
        statement.setString(2, record.host());
        statement.setString(3, "AUTO"); // Kept only for compatibility with the original database shape.
        statement.setInt(4, 0);
        statement.setString(5, record.username());
        statement.setString(6, record.authenticationType());
        statement.setString(7, record.password());
        statement.setString(8, record.privateKeyPath());
        statement.setString(9, record.privateKeyPassphrase());
        statement.setBoolean(10, record.verifyTlsCertificate());
        statement.setBoolean(11, record.apiEnabled());
        statement.setInt(12, record.apiPort());
        statement.setBoolean(13, record.apiTls());
        statement.setBoolean(14, record.restEnabled());
        statement.setInt(15, record.restPort());
        statement.setBoolean(16, record.restTls());
        statement.setBoolean(17, record.sshEnabled());
        statement.setInt(18, record.sshPort());
        if (update) statement.setLong(19, record.id());
    }

    @Override
    public void close() throws SQLException {
        connection.close();
    }
}
