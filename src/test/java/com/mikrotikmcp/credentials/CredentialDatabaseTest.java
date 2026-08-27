package com.mikrotikmcp.credentials;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CredentialDatabaseTest {
    @Test
    void savesReadsAndDeletesAutomaticProfiles() throws Exception {
        var temporaryDirectory = Files.createTempDirectory("mikrotik-mcp-db");
        try (var database = new CredentialDatabase(temporaryDirectory.resolve("credentials.db"))) {
            CredentialRecord record = profile(null, "test-router");

            database.save(record);
            CredentialRecord saved = database.findAll().get(0);
            assertEquals("test-router", saved.name());
            assertEquals("secret", saved.password());
            assertEquals(8728, saved.apiPort());
            assertEquals(80, saved.restPort());
            assertEquals(22, saved.sshPort());

            database.delete(saved.id());
            assertEquals(0, database.findAll().size());
        }
    }

    @Test
    void migratesLegacyProfileWithoutLosingItsEndpoint() throws Exception {
        var path = Files.createTempDirectory("mikrotik-mcp-legacy-db").resolve("credentials.db");
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + path.toAbsolutePath());
             var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE router_credentials ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE, host TEXT NOT NULL, "
                    + "transport TEXT NOT NULL, port INTEGER NOT NULL, username TEXT NOT NULL, "
                    + "auth_type TEXT NOT NULL, password TEXT, private_key_path TEXT, "
                    + "private_key_passphrase TEXT, verify_tls INTEGER NOT NULL DEFAULT 1)");
            statement.executeUpdate("INSERT INTO router_credentials "
                    + "(name,host,transport,port,username,auth_type,password,verify_tls) VALUES "
                    + "('legacy','192.0.2.10','SSH',2222,'admin','PASSWORD','secret',1)");
        }

        try (var database = new CredentialDatabase(path)) {
            CredentialRecord migrated = database.findByName("legacy");
            assertEquals(2222, migrated.sshPort());
            assertEquals(8728, migrated.apiPort());
            assertEquals(80, migrated.restPort());
            assertTrue(migrated.apiEnabled());
            assertTrue(migrated.restEnabled());
            assertTrue(migrated.sshEnabled());
            assertFalse(migrated.apiTls());
            assertFalse(migrated.restTls());
        }
    }

    static CredentialRecord profile(Long id, String name) {
        return new CredentialRecord(id, name, "192.0.2.1", "admin", "PASSWORD", "secret", "", "", true,
                true, 8728, false, true, 80, false, true, 22);
    }
}
