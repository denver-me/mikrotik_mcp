package com.mikrotikmcp.credentials;

public record CredentialRecord(
        Long id,
        String name,
        String host,
        String transport,
        int port,
        String username,
        String authenticationType,
        String password,
        String privateKeyPath,
        String privateKeyPassphrase,
        boolean verifyTlsCertificate
) {
}
