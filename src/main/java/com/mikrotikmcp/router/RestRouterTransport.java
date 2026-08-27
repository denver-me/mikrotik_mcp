package com.mikrotikmcp.router;

import com.mikrotikmcp.credentials.CredentialRecord;
import io.modelcontextprotocol.json.McpJsonDefaults;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.stream.Collectors;

public final class RestRouterTransport implements RouterTransport {
    @Override
    public RouterExecutionResult execute(CredentialRecord profile, CompiledRouterCommand command) throws Exception {
        if (!(command instanceof CompiledRouterCommand.Rest rest)) {
            throw new IllegalArgumentException("REST transport received a non-REST command");
        }
        // RouterOS REST is normally exposed by www-ssl. Port 80 is supported
        // for deliberately unencrypted lab setups; certificate verification
        // controls trust, not whether REST uses TLS.
        String scheme = profile.port() == 80 ? "http" : "https";
        String base = scheme + "://" + profile.host() + ":" + profile.port();
        String query = rest.query().entrySet().stream()
                .map(entry -> encode(entry.getKey()) + "=" + encode(String.valueOf(entry.getValue())))
                .collect(Collectors.joining("&"));
        URI uri = URI.create(base + rest.path() + (query.isBlank() ? "" : "?" + query));
        String body = McpJsonDefaults.getMapper().writeValueAsString(rest.body());
        String auth = Base64.getEncoder().encodeToString(
                (profile.username() + ":" + nullToEmpty(profile.password())).getBytes(StandardCharsets.UTF_8));
        HttpRequest.BodyPublisher publisher = rest.body().isEmpty()
                && (rest.method().equals("GET") || rest.method().equals("DELETE"))
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Basic " + auth)
                .header("Content-Type", "application/json")
                .method(rest.method(), publisher)
                .build();
        HttpResponse<String> response = client(profile).send(request, HttpResponse.BodyHandlers.ofString());
        boolean success = response.statusCode() >= 200 && response.statusCode() < 300;
        return new RouterExecutionResult(success, "HTTP " + response.statusCode(),
                response.body().isBlank() ? List.of() : List.of(response.body()));
    }

    private static HttpClient client(CredentialRecord profile) throws Exception {
        HttpClient.Builder builder = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10));
        if (!profile.verifyTlsCertificate()) builder.sslContext(insecureSslContext());
        return builder.build();
    }

    private static SSLContext insecureSslContext() throws Exception {
        TrustManager[] trustAll = {new X509TrustManager() {
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            public void checkClientTrusted(X509Certificate[] chain, String authType) { }
            public void checkServerTrusted(X509Certificate[] chain, String authType) { }
        }};
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, trustAll, new SecureRandom());
        return context;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String nullToEmpty(String value) { return value == null ? "" : value; }
}
