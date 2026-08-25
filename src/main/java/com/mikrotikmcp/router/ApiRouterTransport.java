package com.mikrotikmcp.router;

import com.mikrotikmcp.credentials.CredentialRecord;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal RouterOS binary API client for one-shot command execution. */
public final class ApiRouterTransport implements RouterTransport {
    @Override
    public RouterExecutionResult execute(CredentialRecord profile, CompiledRouterCommand command) throws Exception {
        if (!(command instanceof CompiledRouterCommand.Api api)) {
            throw new IllegalArgumentException("API transport received a non-API command");
        }
        try (Socket socket = openSocket(profile)) {
            socket.setSoTimeout(30_000);
            ApiConnection connection = new ApiConnection(socket);
            connection.login(profile.username(), profile.password());
            List<ApiSentence> replies = connection.request(api);
            boolean success = replies.stream().noneMatch(reply ->
                    reply.type().equals("!trap") || reply.type().equals("!fatal"));
            List<String> responses = replies.stream().map(ApiSentence::display).toList();
            return new RouterExecutionResult(success, "RouterOS API replies=" + replies.size(), responses);
        }
    }

    private static Socket openSocket(CredentialRecord profile) throws Exception {
        // RouterOS API uses 8728 for plain TCP and 8729 for TLS by convention.
        // The profile's certificate flag applies only to the TLS variant.
        if (profile.port() == 8728) {
            Socket socket = new Socket();
            socket.connect(new InetSocketAddress(profile.host(), profile.port()), 10_000);
            return socket;
        }
        if (profile.verifyTlsCertificate()) {
            Socket socket = javax.net.ssl.SSLSocketFactory.getDefault().createSocket();
            socket.connect(new InetSocketAddress(profile.host(), profile.port()), 10_000);
            ((SSLSocket) socket).startHandshake();
            return socket;
        }
        TrustAll trust = new TrustAll();
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new javax.net.ssl.TrustManager[]{trust}, new SecureRandom());
        SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket();
        socket.connect(new InetSocketAddress(profile.host(), profile.port()), 10_000);
        socket.startHandshake();
        return socket;
    }

    private static final class ApiConnection {
        private final DataInputStream input;
        private final DataOutputStream output;

        private ApiConnection(Socket socket) throws Exception {
            input = new DataInputStream(socket.getInputStream());
            output = new DataOutputStream(socket.getOutputStream());
        }

        private void login(String username, String password) throws Exception {
            List<ApiSentence> first = send(List.of("/login", "=name=" + username, "=password=" + empty(password)));
            String challenge = first.stream().flatMap(sentence -> sentence.words().stream())
                    .filter(word -> word.startsWith("=ret=")).findFirst().orElse(null);
            if (challenge == null) return;
            String hexChallenge = challenge.substring("=ret=".length());
            byte[] challengeBytes = HexFormat.of().parseHex(hexChallenge);
            MessageDigest md5 = MessageDigest.getInstance("MD5");
            md5.update(empty(password).getBytes(StandardCharsets.UTF_8));
            String response = "00" + HexFormat.of().formatHex(md5.digest(challengeBytes));
            List<ApiSentence> second = send(List.of("/login", "=name=" + username, "=response=" + response));
            requireNoFailure(second, "RouterOS API login failed");
        }

        private List<ApiSentence> request(CompiledRouterCommand.Api command) throws Exception {
            List<String> words = new ArrayList<>();
            words.add(command.command());
            command.attributes().forEach((key, value) -> words.add("=" + key + "=" + value));
            command.queries().forEach(query -> words.add("?" + query));
            List<ApiSentence> replies = send(words);
            requireNoFailure(replies, "RouterOS API command failed");
            return replies;
        }

        private List<ApiSentence> send(List<String> words) throws Exception {
            for (String word : words) writeWord(word);
            output.writeByte(0);
            output.flush();
            List<ApiSentence> sentences = new ArrayList<>();
            while (true) {
                ApiSentence sentence = readSentence();
                sentences.add(sentence);
                if (sentence.type().equals("!done") || sentence.type().equals("!trap")
                        || sentence.type().equals("!fatal")) return sentences;
            }
        }

        private void writeWord(String word) throws Exception {
            byte[] bytes = word.getBytes(StandardCharsets.UTF_8);
            writeLength(bytes.length);
            output.write(bytes);
        }

        private ApiSentence readSentence() throws Exception {
            List<String> words = new ArrayList<>();
            while (true) {
                int length = readLength();
                if (length == 0) break;
                byte[] bytes = input.readNBytes(length);
                if (bytes.length != length) throw new java.io.EOFException("Unexpected end of RouterOS API response");
                words.add(new String(bytes, StandardCharsets.UTF_8));
            }
            if (words.isEmpty()) throw new java.io.IOException("Empty RouterOS API response sentence");
            return new ApiSentence(words.get(0), words);
        }

        private void writeLength(int length) throws Exception {
            if (length < 0x80) output.writeByte(length);
            else if (length < 0x4000) { output.writeByte((length >> 8) | 0x80); output.writeByte(length); }
            else if (length < 0x200000) { output.writeByte((length >> 16) | 0xC0); output.writeByte(length >> 8); output.writeByte(length); }
            else if (length < 0x10000000) { output.writeByte((length >> 24) | 0xE0); output.writeByte(length >> 16); output.writeByte(length >> 8); output.writeByte(length); }
            else { output.writeByte(0xF0); output.writeInt(length); }
        }

        private int readLength() throws Exception {
            int first = input.readUnsignedByte();
            if ((first & 0x80) == 0) return first;
            if ((first & 0xC0) == 0x80) return ((first & 0x3F) << 8) | input.readUnsignedByte();
            if ((first & 0xE0) == 0xC0) return ((first & 0x1F) << 16) | (input.readUnsignedByte() << 8) | input.readUnsignedByte();
            if ((first & 0xF0) == 0xE0) return ((first & 0x0F) << 24) | (input.readUnsignedByte() << 16) | (input.readUnsignedByte() << 8) | input.readUnsignedByte();
            if (first == 0xF0) return input.readInt();
            throw new java.io.IOException("Invalid RouterOS API word length");
        }

        private static void requireNoFailure(List<ApiSentence> replies, String message) throws Exception {
            replies.stream().filter(reply -> reply.type().equals("!trap") || reply.type().equals("!fatal"))
                    .findFirst().ifPresent(reply -> { throw new ApiException(message + ": " + reply.display()); });
        }
    }

    private record ApiSentence(String type, List<String> words) {
        private String display() { return String.join(" ", words); }
    }

    private static final class ApiException extends RuntimeException {
        private ApiException(String message) { super(message); }
    }

    private static String empty(String value) { return value == null ? "" : value; }

    private static final class TrustAll implements javax.net.ssl.X509TrustManager {
        public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        public void checkClientTrusted(X509Certificate[] chain, String authType) { }
        public void checkServerTrusted(X509Certificate[] chain, String authType) { }
    }
}
