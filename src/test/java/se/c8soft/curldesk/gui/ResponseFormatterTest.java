package se.c8soft.curldesk.gui;
import org.junit.jupiter.api.Test;
import se.c8soft.curldesk.model.CurlResponse;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

class ResponseFormatterTest {
    CurlResponse r(String type,String body) {
        return new CurlResponse(0,200,0,body.length(),type,"",body.getBytes(StandardCharsets.UTF_8),false,"");
    }
    @Test void jsonPrettyPrint() {
        var v=ResponseFormatter.format(r("application/json","{\"a\":1}"));
        assertEquals("{\"a\":1}",v.raw()); assertTrue(v.formatted().contains("\n"));
    }
    @Test void xmlPrettyPrint() {
        var v=ResponseFormatter.format(r("application/xml","<a><b>hello</b></a>"));
        assertTrue(v.formatted().contains("\n")); assertTrue(v.formatted().contains("<b>hello</b>"));
    }
    @Test void xmlRejectDoctype() {
        assertThrows(Exception.class,()->ResponseFormatter.prettyXml("<!DOCTYPE a [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><a>&x;</a>"));
    }
    @Test void binaryPreview() {
        assertTrue(ResponseFormatter.format(r("application/octet-stream","hi")).raw().contains("Binary"));
    }
}
