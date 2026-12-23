package se.c8soft.curldesk.storage;

import se.c8soft.curldesk.model.CurlRequest;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Versioned, editable request settings. Never contains the Auth password/token field. */
public record RequestSession(int formatVersion, String method, String url, String headers,
                             String bodyMode, String bodyType, String textBody, String bodyFile,
                             CurlRequest.AuthType authType, String username, boolean verify,
                             String ca, String certificate, String key, boolean redirects,
                             int timeoutSeconds) {
    public static final int FORMAT_VERSION = 1;
    public static final int MAX_TEXT = 2 * 1024 * 1024;

    public RequestSession {
        if (formatVersion != FORMAT_VERSION) throw new IllegalArgumentException("Unsupported session format.");
        if (!Set.of("GET","POST","PUT","PATCH","DELETE","HEAD","OPTIONS").contains(method))
            throw new IllegalArgumentException("Unknown HTTP method.");
        if (!Set.of("None","Text","File").contains(bodyMode)
                || !Set.of("Plain text","JSON","XML","HTML").contains(bodyType))
            throw new IllegalArgumentException("Unknown body option.");
        Objects.requireNonNull(authType);
        for (String value : List.of(url,username,bodyFile,ca,certificate,key))
            CurlRequest.safeLine(value);
        if (!url.isBlank()) {
            URI uri;
            try { uri = URI.create(url); }
            catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Invalid session URL."); }
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost()==null || uri.getUserInfo()!=null || uri.getFragment()!=null)
                throw new IllegalArgumentException("Session URL must be HTTP(S), without embedded credentials or fragments.");
        }
        if (timeoutSeconds < 1 || timeoutSeconds > 600) throw new IllegalArgumentException("Invalid timeout.");
        if (textBody == null || textBody.length() > MAX_TEXT)
            throw new IllegalArgumentException("Session text body exceeds the 2 Mi-character limit.");
        headers = filterHeaders(headers);
        if (!bodyMode.equals("Text")) textBody = "";
        if (!bodyMode.equals("File")) bodyFile = "";
        if (authType != CurlRequest.AuthType.BASIC && authType != CurlRequest.AuthType.DIGEST) username = "";
    }

    /** Conservative name-based exclusion; cannot detect arbitrary secrets in URL/body/header values. */
    public static String filterHeaders(String raw) {
        if (raw == null || raw.length() > 60_000) throw new IllegalArgumentException("Invalid or oversized headers.");
        List<String> retained = new ArrayList<>();
        int count = 0;
        for (String line : raw.split("\\R")) {
            if (line.isBlank()) continue;
            if (++count > 200) throw new IllegalArgumentException("Too many headers.");
            CurlRequest.safeLine(line);
            int colon = line.indexOf(':');
            if (colon < 1 || !line.substring(0,colon).matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+"))
                throw new IllegalArgumentException("Headers must use Name: Value format.");
            String name = line.substring(0,colon).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
            if (name.contains("auth") || name.contains("cookie") || name.contains("token")
                    || name.contains("secret") || name.contains("password") || name.contains("credential")
                    || name.contains("session") || name.contains("key") || name.contains("signature")) continue;
            retained.add(line);
        }
        return String.join("\n",retained);
    }

    @Override public String toString() { return "RequestSession[format=" + formatVersion + ", redacted]"; }
}
