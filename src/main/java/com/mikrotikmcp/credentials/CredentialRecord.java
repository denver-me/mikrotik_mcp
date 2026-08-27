package com.mikrotikmcp.credentials;

/** Local router credentials plus the MCP-owned automatic transport policy. */
public record CredentialRecord(
        Long id,
        String name,
        String host,
        String username,
        String authenticationType,
        String password,
        String privateKeyPath,
        String privateKeyPassphrase,
        boolean verifyTlsCertificate,
        boolean apiEnabled,
        int apiPort,
        boolean apiTls,
        boolean restEnabled,
        int restPort,
        boolean restTls,
        boolean sshEnabled,
        int sshPort
) {
    public boolean hasPassword() {
        return password != null && !password.isBlank();
    }

    public boolean hasUsableSshAuthentication() {
        if ("SSH_KEY".equalsIgnoreCase(authenticationType) || "KEY".equalsIgnoreCase(authenticationType)) {
            return privateKeyPath != null && !privateKeyPath.isBlank();
        }
        return hasPassword();
    }
}
