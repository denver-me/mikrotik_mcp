package com.mikrotikmcp.router.transport;

import com.mikrotikmcp.credentials.CredentialRecord;
import com.mikrotikmcp.router.model.CompiledRouterCommand;
import org.apache.sshd.client.SshClient;
import org.apache.sshd.client.channel.ClientChannelEvent;
import org.apache.sshd.client.session.ClientSession;
import org.apache.sshd.common.config.keys.FilePasswordProvider;
import org.apache.sshd.common.util.security.SecurityUtils;

import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;

public final class SshRouterTransport implements RouterTransport {
    @Override
    public TransportExecutionResult execute(CredentialRecord profile, CompiledRouterCommand command) throws Exception {
        if (!(command instanceof CompiledRouterCommand.Ssh ssh)) {
            throw new IllegalArgumentException("SSH transport received a non-SSH command");
        }
        try (SshClient client = SshClient.setUpDefaultClient()) {
            client.start();
            try (ClientSession session = client.connect(profile.username(), profile.host(), profile.sshPort())
                    .verify(Duration.ofSeconds(3)).getSession()) {
                authenticate(session, profile);
                ByteArrayOutputStream stdout = new ByteArrayOutputStream();
                ByteArrayOutputStream stderr = new ByteArrayOutputStream();
                try (var channel = session.createExecChannel(ssh.command())) {
                    channel.setOut(stdout);
                    channel.setErr(stderr);
                    channel.open().verify(Duration.ofSeconds(15));
                    channel.waitFor(EnumSet.of(ClientChannelEvent.CLOSED), Duration.ofSeconds(30).toMillis());
                    Integer exit = channel.getExitStatus();
                    String output = stdout.toString(java.nio.charset.StandardCharsets.UTF_8);
                    String error = stderr.toString(java.nio.charset.StandardCharsets.UTF_8);
                    boolean success = exit == null || exit == 0;
                    return new TransportExecutionResult(success, "SSH exit=" + exit,
                            List.of(output, error).stream().filter(value -> !value.isBlank()).toList());
                }
            }
            finally {
                client.stop();
            }
        }
    }

    private static void authenticate(ClientSession session, CredentialRecord profile) throws Exception {
        if ("key".equalsIgnoreCase(profile.authenticationType())
                || "SSH_KEY".equalsIgnoreCase(profile.authenticationType())) {
            if (profile.privateKeyPath() == null || profile.privateKeyPath().isBlank()) {
                throw new IllegalArgumentException("SSH key authentication requires privateKeyPath");
            }
            var keys = SecurityUtils.getKeyPairResourceParser().loadKeyPairs(
                    null,
                    Path.of(profile.privateKeyPath()),
                    FilePasswordProvider.of(profile.privateKeyPassphrase()));
            for (var key : keys) session.addPublicKeyIdentity(key);
        }
        else {
            if (profile.password() == null || profile.password().isBlank()) {
                throw new IllegalArgumentException("Password authentication requires a password");
            }
            session.addPasswordIdentity(profile.password());
        }
        session.auth().verify(Duration.ofSeconds(15));
    }
}
