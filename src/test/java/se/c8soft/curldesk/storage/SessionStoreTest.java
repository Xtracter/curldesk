package se.c8soft.curldesk.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import se.c8soft.curldesk.model.CurlRequest;
import java.io.IOException;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class SessionStoreTest {
    @TempDir Path temp;

    private RequestSession session(String headers, String body) {
        return new RequestSession(1,"POST","https://localhost:8443/xia?format=xml",headers,
                "Text","XML",body,"unused.txt",CurlRequest.AuthType.BASIC,"fred",true,
                "ca.pem","client.pem","key.pem",false,42);
    }

    @Test void roundTripAllRequestSettings() throws Exception {
        var original=session("Accept: application/xml\nContent-Type: application/xml\nX-Project: Cornelia","<root>åäö</root>");
        Path path=temp.resolve("project.curldesk.json");
        SessionStore.save(path,original);
        assertEquals(original,SessionStore.load(path));
        assertEquals("",original.bodyFile());
        assertTrue(Files.readString(path).contains("formatVersion"));
    }

    @Test void neverPersistCredentialHeaders() throws Exception {
        var original=session("Authorization: Bearer AUTH_SECRET\nProxy-Authorization: BASIC_SECRET\n" +
                "Cookie: COOKIE_SECRET\nX-API-Key: KEY_SECRET\nx_access_TOKEN: TOKEN_SECRET\n" +
                "Accept: application/json\nX-Project: demo","<root/>");
        Path path=temp.resolve("auth.curldesk.json");
        SessionStore.save(path,original);
        String json=Files.readString(path);
        assertFalse(json.contains("SECRET"));
        assertFalse(json.contains("\"secret\""));
        assertEquals("Accept: application/json\nX-Project: demo",SessionStore.load(path).headers());
        assertEquals(CurlRequest.AuthType.BASIC,SessionStore.load(path).authType());
        assertEquals("fred",SessionStore.load(path).username());
    }

    @Test void overwriteSession() throws Exception {
        Path path=temp.resolve("replace.curldesk.json");
        SessionStore.save(path,session("Accept: text/plain","first"));
        var next=session("Accept: application/xml","second");
        SessionStore.save(path,next);
        assertEquals(next,SessionStore.load(path));
        try(var files=Files.list(temp)) { assertEquals(1,files.count()); }
    }

    @Test void rejectUnknownVersionAndUnexpectedFields() throws Exception {
        Path path=temp.resolve("invalid.curldesk.json");
        SessionStore.save(path,session("",""));
        String json=Files.readString(path);
        Files.writeString(path,json.replaceFirst("\"formatVersion\"\\s*:\\s*1","\"formatVersion\":99"));
        assertThrows(IOException.class,()->SessionStore.load(path));
        Files.writeString(path,json.replaceFirst("\\{","{ \"password\":\"not-allowed\","));
        assertThrows(IOException.class,()->SessionStore.load(path));
        Files.writeString(path,"{}");
        assertThrows(IOException.class,()->SessionStore.load(path));
    }

    @Test void rejectsEmbeddedUrlCredentialsAndBadHeaders() {
        assertThrows(IllegalArgumentException.class,()->new RequestSession(1,"GET","https://fred:password@localhost", "",
                "None","Plain text","","",CurlRequest.AuthType.NONE,"",true,"","","",false,30));
        assertThrows(IllegalArgumentException.class,()->session("not-a-header",""));
    }

    @Test void fileModeSavesPathNotBytes() throws Exception {
        var original=new RequestSession(1,"PUT","http://localhost:8080/upload","Content-Type: application/octet-stream",
                "File","Plain text","ignored draft", "C:\\project\\upload.bin",CurlRequest.AuthType.BEARER,
                "ignored",true,"","","",false,30);
        Path path=temp.resolve("file.curldesk.json");
        SessionStore.save(path,original);
        assertEquals(original,SessionStore.load(path));
        assertEquals("",original.textBody());
        assertEquals("",original.username());
        assertEquals("C:\\project\\upload.bin",original.bodyFile());
    }

    @Test void oversizedAndInvalidFilesRejected() throws Exception {
        Path path=temp.resolve("invalid.curldesk.json");
        try(var out=Files.newOutputStream(path)) {
            out.write(new byte[SessionStore.MAX_FILE_BYTES+1]);
        }
        assertThrows(IOException.class,()->SessionStore.load(path));
        assertThrows(IOException.class,()->SessionStore.load(temp));
        Files.writeString(path,"{\"formatVersion\":1,\"formatVersion\":1}");
        assertThrows(IOException.class,()->SessionStore.load(path));
    }
}
