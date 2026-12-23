package se.c8soft.curldesk.core;

import org.junit.jupiter.api.Test;
import se.c8soft.curldesk.model.CurlRequest;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ValidationTest {
    CurlRequest req(String url,List<String> headers,boolean redirects) {
        return new CurlRequest("GET",url,headers,null,null,CurlRequest.Auth.none(),CurlRequest.Tls.defaults(),redirects,30);
    }
    @Test void rejectOtherProtocolsAndEmbeddedCredentials() {
        assertThrows(IllegalArgumentException.class,()->req("file:///etc/passwd",List.of(),false));
        assertThrows(IllegalArgumentException.class,()->req("http://user:pw@example.com",List.of(),false));
    }
    @Test void rejectHeaderInjectionAndSensitiveRedirect() {
        assertThrows(IllegalArgumentException.class,()->req("http://localhost",List.of("X: test\noutput = bad"),false));
        assertThrows(IllegalArgumentException.class,()->req("http://localhost",List.of("Authorization: Bearer abc"),true));
    }
    @Test void noSecretsInProcessArguments() {
        assertEquals(List.of("curl","-q","--config","-"),CurlCommandBuilder.command("curl"));
        assertFalse(req("http://localhost/?secret=abc",List.of(),false).toString().contains("abc"));
    }
}
