package se.c8soft.curldesk.core;

import se.c8soft.curldesk.model.CurlRequest;
import java.nio.file.Path;
import java.util.List;

public final class CurlCommandBuilder {
    private CurlCommandBuilder() {}
    // -q must be first: never load implicit ~/.curlrc. Secrets go to curl via stdin.
    public static List<String> command(String executable) { return List.of(executable, "-q", "--config", "-"); }

    static String config(CurlRequest r, Path headers, Path output, Path requestBody) {
        StringBuilder b = new StringBuilder("silent\nshow-error\ngloboff\n");
        option(b, "proto", "=http,https");
        // Even when redirects are enabled, never downgrade HTTPS to HTTP.
        option(b, "proto-redir", r.url().regionMatches(true,0,"https:",0,6) ? "=https" : "=http,https");
        option(b,"url",r.url());
        if (r.method().equals("HEAD")) b.append("head\n");
        else option(b,"request",r.method());
        if (r.redirects()) { b.append("location\n"); option(b,"max-redirs","10"); }
        option(b,"connect-timeout",Integer.toString(Math.min(15,r.timeoutSeconds())));
        option(b,"max-time",Integer.toString(r.timeoutSeconds()));
        option(b,"max-filesize",Long.toString(CurlRequest.MAX_BYTES));
        option(b,"dump-header",headers.toString());
        option(b,"output",output.toString());
        option(b,"write-out","%{http_code}\n%{time_total}\n%{size_download}\n%{content_type}\n");
        for (String h : r.headers()) option(b,"header",h);
        if (requestBody != null) option(b,"data-binary","@" + requestBody);
        switch (r.auth().type()) {
            case BASIC, DIGEST -> {
                b.append(r.auth().type() == CurlRequest.AuthType.BASIC ? "basic\n" : "digest\n");
                option(b,"user",r.auth().username()+":"+r.auth().secret());
            }
            case BEARER -> option(b,"header","Authorization: Bearer "+r.auth().secret());
            case NONE -> {}
        }
        if (!r.tls().verify()) b.append("insecure\n");
        if (r.tls().ca() != null) option(b,"cacert",r.tls().ca().toAbsolutePath().toString());
        if (r.tls().certificate() != null) option(b,"cert",r.tls().certificate().toAbsolutePath().toString());
        if (r.tls().key() != null) option(b,"key",r.tls().key().toAbsolutePath().toString());
        return b.toString();
    }

    static void option(StringBuilder b, String name, String value) {
        // curl config-file escaping (NOT shell escaping).
        if (value.codePoints().anyMatch(c -> c == 0 || c == 13 || (c < 32 && c != 10)))
            throw new IllegalArgumentException("Unsupported control character in curl option.");
        b.append(name).append(" = \"").append(value.replace("\\","\\\\")
                .replace("\"","\\\"").replace("\n","\\n")).append("\"\n");
    }
}
