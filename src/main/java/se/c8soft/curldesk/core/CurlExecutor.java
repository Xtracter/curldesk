package se.c8soft.curldesk.core;

import se.c8soft.curldesk.model.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Comparator;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

public final class CurlExecutor {
    private static final long HEADER_LIMIT = 1024 * 1024;
    private final String executable;
    public CurlExecutor() { this(CurlLocator.executable()); }
    public CurlExecutor(String executable) { this.executable = executable; }

    public CurlResponse execute(CurlRequest request, Cancellation cancel) throws IOException, InterruptedException {
        if (cancel.isCancelled()) return cancelled();
        Path dir = Files.createTempDirectory("curldesk-");
        Process process = null;
        try {
            Path headers = dir.resolve("headers"), body = dir.resolve("body"), stats = dir.resolve("stats");
            Path input = null;
            byte[] data = request.body();
            if (data != null || request.bodyFile() != null) {
                input = dir.resolve("request");
                if (data != null) Files.write(input,data);
                else {
                    if (!Files.isRegularFile(request.bodyFile())) throw new IOException("Request body must be a regular file.");
                    try (InputStream in = Files.newInputStream(request.bodyFile());
                         OutputStream out = Files.newOutputStream(input)) {
                        byte[] buffer = new byte[8192]; long size = 0; int n;
                        while ((n = in.read(buffer)) != -1) {
                            if (cancel.isCancelled()) return cancelled();
                            if ((size += n) > CurlRequest.MAX_BYTES) throw new IOException("Request file exceeds 32 MiB.");
                            out.write(buffer,0,n);
                        }
                    }
                }
            }
            if (cancel.isCancelled()) return cancelled();
            String config = CurlCommandBuilder.config(request,headers,body,input);
            ProcessBuilder pb = new ProcessBuilder(CurlCommandBuilder.command(executable));
            pb.redirectOutput(stats.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
            pb.environment().remove("SSLKEYLOGFILE");
            process = pb.start();
            cancel.attach(process);
            try (OutputStream stdin = process.getOutputStream()) {
                stdin.write(config.getBytes(StandardCharsets.UTF_8));
            } catch (IOException ex) {
                if (cancel.isCancelled()) return cancelled();
                // curl may reject a config before consuming it. Continue to obtain exit status.
                if (process.isAlive()) throw ex;
            }

            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(request.timeoutSeconds()+5L);
            String limit = "";
            while (!process.waitFor(50,TimeUnit.MILLISECONDS)) {
                if (cancel.isCancelled()) return cancelled();
                if (size(headers) > HEADER_LIMIT || size(body) > CurlRequest.MAX_BYTES || size(stats) > 65536) {
                    limit = "Response exceeded the configured size limit."; break;
                }
                if (System.nanoTime() > deadline) { limit = "Request timed out."; break; }
            }
            if (cancel.isCancelled()) return cancelled();
            if (!limit.isEmpty()) { process.destroyForcibly(); process.waitFor(); }
            int exit = process.exitValue();
            String[] fields = new String(read(stats,65536),StandardCharsets.UTF_8).split("\\R",4);
            int status = (int) number(fields,0);
            double seconds = number(fields,1);
            long downloaded = (long) number(fields,2);
            String type = fields.length > 3 ? fields[3].strip() : "";
            if (size(headers) > HEADER_LIMIT || size(body) > CurlRequest.MAX_BYTES || size(stats) > 65536)
                limit = "Response exceeded the configured size limit; data truncated.";
            return new CurlResponse(exit,status,seconds,downloaded,type,
                    new String(read(headers, HEADER_LIMIT),StandardCharsets.ISO_8859_1),
                    request.method().equals("HEAD") ? new byte[0] : read(body,CurlRequest.MAX_BYTES),false,limit.isEmpty()? exitNote(exit):limit);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(5,TimeUnit.SECONDS);
            }
            cancel.detach();
            try (Stream<Path> paths = Files.walk(dir)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static long size(Path p) throws IOException { return Files.exists(p) ? Files.size(p) : 0; }
    private static byte[] read(Path p,long max) throws IOException {
        if (!Files.exists(p)) return new byte[0];
        try (InputStream in = Files.newInputStream(p)) { return in.readNBytes((int)max); }
    }
    private static double number(String[] a,int i) {
        try { return Double.parseDouble(a[i]); } catch (RuntimeException ex) { return 0; }
    }
    private static CurlResponse cancelled() {
        return new CurlResponse(-1,0,0,0,"","",new byte[0],true,"Request cancelled.");
    }
    public static String exitNote(int code) {
        return switch (code) {
            case 0 -> "Transfer completed.";
            case 5,6 -> "Could not resolve host or proxy.";
            case 7 -> "Could not connect.";
            case 28 -> "Operation timed out.";
            case 35 -> "TLS handshake failed.";
            case 47 -> "Too many redirects.";
            case 51,60 -> "TLS peer verification failed. Check the certificate or CA.";
            case 58 -> "Client certificate problem.";
            case 63 -> "Response exceeds maximum size.";
            case 77 -> "Could not read CA certificate.";
            default -> "curl exited with code " + code + ". See curl documentation for the exit code.";
        };
    }
}
