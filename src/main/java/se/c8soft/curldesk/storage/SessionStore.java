package se.c8soft.curldesk.storage;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.*;
import java.util.Objects;

/** Local JSON files, bounded reads, strict schema and same-directory atomic replacement. */
public final class SessionStore {
    public static final String EXTENSION = ".curldesk.json";
    public static final int MAX_FILE_BYTES = 16 * 1024 * 1024;
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);

    private SessionStore() {}

    public static RequestSession load(Path path) throws IOException {
        if (!Files.isRegularFile(path)) throw new IOException("Session is not a regular file.");
        try (var in = Files.newInputStream(path)) {
            byte[] data = in.readNBytes(MAX_FILE_BYTES + 1);
            if (data.length > MAX_FILE_BYTES) throw new IOException("Session exceeds 16 MiB.");
            return JSON.readValue(data,RequestSession.class);
        }
    }

    public static void save(Path path, RequestSession session) throws IOException {
        Objects.requireNonNull(session);
        byte[] data = JSON.writerWithDefaultPrettyPrinter().writeValueAsBytes(session);
        if (data.length > MAX_FILE_BYTES) throw new IOException("Session exceeds 16 MiB.");
        Path target = path.toAbsolutePath().normalize();
        Path tmp = Files.createTempFile(target.getParent(),".curldesk-",".tmp");
        try {
            Files.write(tmp,data,StandardOpenOption.TRUNCATE_EXISTING);
            try {
                Files.move(tmp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp,target,StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
