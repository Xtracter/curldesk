package se.c8soft.curldesk.model;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public record CurlRequest(String method, String url, List<String> headers,
                          byte[] body, Path bodyFile, Auth auth, Tls tls,
                          boolean redirects, int timeoutSeconds) {
    public static final long MAX_BYTES = 32L * 1024 * 1024;
    public enum AuthType { NONE, BASIC, DIGEST, BEARER }
    public record Auth(AuthType type, String username, String secret) {
        public Auth {
            Objects.requireNonNull(type);
            username = Objects.requireNonNullElse(username, "");
            secret = Objects.requireNonNullElse(secret, "");
            safeLine(username); safeLine(secret);
            if ((type == AuthType.BASIC || type == AuthType.DIGEST) && username.contains(":"))
                throw new IllegalArgumentException("Username must not contain a colon.");
            if (type != AuthType.NONE && secret.isEmpty())
                throw new IllegalArgumentException("Enter a password or token.");
        }
        public static Auth none() { return new Auth(AuthType.NONE, "", ""); }
        @Override public String toString() { return "Auth[" + type + ", redacted]"; }
    }
    public record Tls(boolean verify, Path ca, Path certificate, Path key) {
        public Tls {
            if (key != null && certificate == null)
                throw new IllegalArgumentException("A client key requires a certificate.");
        }
        public static Tls defaults() { return new Tls(true, null, null, null); }
    }

    public CurlRequest {
        if (!Set.of("GET","POST","PUT","PATCH","DELETE","HEAD","OPTIONS").contains(method))
            throw new IllegalArgumentException("Unsupported HTTP method.");
        safeLine(url);
        URI uri;
        try { uri = URI.create(url); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Enter a valid HTTP(S) URL."); }
        if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null)
            throw new IllegalArgumentException("Use an HTTP(S) URL without embedded credentials or a fragment.");
        headers = List.copyOf(headers);
        if (headers.size() > 200) throw new IllegalArgumentException("Too many headers.");
        for (String line : headers) {
            safeLine(line);
            int colon = line.indexOf(':');
            if (colon < 1 || !line.substring(0,colon).matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+"))
                throw new IllegalArgumentException("Headers must use Name: Value format.");
        }
        if (headers.stream().mapToInt(String::length).sum() > 60_000)
            throw new IllegalArgumentException("Headers exceed 60,000 characters.");
        body = body == null ? null : body.clone();
        if (body != null && body.length > MAX_BYTES) throw new IllegalArgumentException("Request body exceeds 32 MiB.");
        if (body != null && bodyFile != null) throw new IllegalArgumentException("Choose text OR file body.");
        if ("HEAD".equals(method) && (body != null || bodyFile != null))
            throw new IllegalArgumentException("HEAD requests cannot have a body.");
        Objects.requireNonNull(auth); Objects.requireNonNull(tls);
        if (redirects && (auth.type != AuthType.NONE || !headers.isEmpty() || body != null || bodyFile != null
                || tls.certificate != null || !Set.of("GET","HEAD").contains(method)))
            throw new IllegalArgumentException("Redirects are allowed only for GET/HEAD without custom headers, body or credentials.");
        if (timeoutSeconds < 1 || timeoutSeconds > 600)
            throw new IllegalArgumentException("Timeout must be 1–600 seconds.");
    }
    public static void safeLine(String value) {
        if (value == null || value.length() > 65_536 || value.codePoints().anyMatch(c -> c < 32 || c == 127))
            throw new IllegalArgumentException("Invalid control character or oversized field.");
    }
    @Override public byte[] body() { return body == null ? null : body.clone(); }
    @Override public String toString() { return "CurlRequest[" + method + ", redacted]"; }
}
