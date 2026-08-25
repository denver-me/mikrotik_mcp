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
import java.util.List;

/** Basic SQLite persistence for local router profiles and credentials. */
public final class CredentialDatabase implements AutoCloseable {

    private final Connection connection;

    public CredentialDatabase(Path databasePath) throws SQLException, IOException {
        Path parent = databasePath.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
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
                "SELECT id, name, host, transport, port, username, auth_type, password, "
                        + "private_key_path, private_key_passphrase, verify_tls FROM router_credentials "
                        + "ORDER BY name")) {
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    records.add(read(result));
                }
            }
        }
        return records;
    }

    public CredentialRecord findByName(String name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id, name, host, transport, port, username, auth_type, password, "
                        + "private_key_path, private_key_passphrase, verify_tls "
                        + "FROM router_credentials WHERE name=?")) {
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
                            + "private_key_path, private_key_passphrase, verify_tls) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                bind(statement, record, false);
                statement.executeUpdate();
            }
        }
        else {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE router_credentials SET name=?, host=?, transport=?, port=?, username=?, "
                            + "auth_type=?, password=?, private_key_path=?, private_key_passphrase=?, "
                            + "verify_tls=? WHERE id=?")) {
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
                    + "verify_tls INTEGER NOT NULL DEFAULT 1"
                    + ")");
        }
    }

    private static CredentialRecord read(ResultSet result) throws SQLException {
        return new CredentialRecord(
                result.getLong("id"),
                result.getString("name"),
                result.getString("host"),
                result.getString("transport"),
                result.getInt("port"),
                result.getString("username"),
                result.getString("auth_type"),
                result.getString("password"),
                result.getString("private_key_path"),
                result.getString("private_key_passphrase"),
                result.getBoolean("verify_tls"));
    }

    private static void bind(
            PreparedStatement statement,
            CredentialRecord record,
            boolean update
    ) throws SQLException {
        statement.setString(1, record.name());
        statement.setString(2, record.host());
        statement.setString(3, record.transport());
        statement.setInt(4, record.port());
        statement.setString(5, record.username());
        statement.setString(6, record.authenticationType());
        statement.setString(7, record.password());
        statement.setString(8, record.privateKeyPath());
        statement.setString(9, record.privateKeyPassphrase());
        statement.setBoolean(10, record.verifyTlsCertificate());
        if (update) {
            statement.setLong(11, record.id());
        }
    }

    @Override
    public void close() throws SQLException {
        connection.close();
    }
}
