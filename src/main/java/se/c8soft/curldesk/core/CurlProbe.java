package se.c8soft.curldesk.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

/** Checks the chosen executable without issuing an HTTP request. */
public final class CurlProbe {
    private static final int OUTPUT_LIMIT = 8192;
    private static final int TIMEOUT_SECONDS = 5;
    private CurlProbe() {}
    public record Result(boolean success,String message) {}

    public static Result check(String executable) throws IOException,InterruptedException {
        Path output=Files.createTempFile("curldesk-version-",".txt");
        Process process=null;
        try {
            // Pass a single executable argument, not shell text.
            var builder=new ProcessBuilder(executable,"-q","--version")
                    .redirectErrorStream(true).redirectOutput(output.toFile());
            builder.environment().remove("SSLKEYLOGFILE");
            process=builder.start();
            process.getOutputStream().close();
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
            while (!process.waitFor(50,TimeUnit.MILLISECONDS)) {
                if (Files.size(output)>OUTPUT_LIMIT)
                    return new Result(false,"Version output exceeded 8 KiB.");
                if (System.nanoTime()>=deadline)
                    return new Result(false,"Version check timed out after 5 seconds.");
            }
            if (Files.size(output)>OUTPUT_LIMIT) return new Result(false,"Version output exceeded 8 KiB.");
            String text;
            try (var in=Files.newInputStream(output)) {
                text=new String(in.readNBytes(OUTPUT_LIMIT),StandardCharsets.UTF_8);
            }
            boolean valid=process.exitValue()==0 && text.startsWith("curl ");
            return new Result(valid,valid?text.strip():"The executable did not report a valid curl version.");
        } finally {
            if (process!=null && process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(2,TimeUnit.SECONDS);
            }
            Files.deleteIfExists(output);
        }
    }
}
