package com.mikrotikmcp.credentials;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CredentialDatabaseTest {

    @Test
    void savesReadsAndDeletesCredentialProfiles() throws Exception {
        var temporaryDirectory = Files.createTempDirectory("mikrotik-mcp-db");
        try (var database = new CredentialDatabase(temporaryDirectory.resolve("credentials.db"))) {
            CredentialRecord record = new CredentialRecord(
                    null,
                    "test-router",
                    "192.0.2.1",
                    "SSH",
                    22,
                    "admin",
                    "PASSWORD",
                    "secret",
                    "",
                    "",
                    true);

            database.save(record);
            CredentialRecord saved = database.findAll().get(0);
            assertEquals("test-router", saved.name());
            assertEquals("secret", saved.password());

            database.delete(saved.id());
            assertEquals(0, database.findAll().size());
        }
    }
}
