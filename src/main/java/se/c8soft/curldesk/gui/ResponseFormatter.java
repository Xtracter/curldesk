package se.c8soft.curldesk.gui;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import se.c8soft.curldesk.model.CurlResponse;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.xml.sax.InputSource;
import org.xml.sax.helpers.DefaultHandler;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.Locale;
import java.util.regex.Pattern;

public final class ResponseFormatter {
    public record View(String raw, String formatted, String syntax) {}
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int PREVIEW_LIMIT = 1024 * 1024;
    private static final Pattern CHARSET = Pattern.compile("(?i)charset\\s*=\\s*\"?([^;\"\\s]+)");
    private ResponseFormatter() {}

    public static View format(CurlResponse response) {
        byte[] bytes = response.body();
        if (bytes.length == 0) return new View("","",SyntaxConstants.SYNTAX_STYLE_NONE);
        String type = response.contentType().toLowerCase(Locale.ROOT);
        if (type.startsWith("image/") || type.startsWith("audio/") || type.startsWith("video/")
                || type.contains("application/octet-stream") || type.contains("application/pdf")
                || type.contains("application/zip"))
            return binary(bytes.length);
        boolean truncated = bytes.length > PREVIEW_LIMIT;
        Charset charset = StandardCharsets.UTF_8;
        var matcher = CHARSET.matcher(response.contentType());
        if (matcher.find()) {
            try { charset = Charset.forName(matcher.group(1)); } catch (IllegalArgumentException ignored) {}
        }
        String raw;
        try {
            var decoder = charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            if (truncated) decoder.onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
            raw = decoder.decode(ByteBuffer.wrap(bytes,0,Math.min(bytes.length,PREVIEW_LIMIT))).toString();
        } catch (CharacterCodingException ex) { return binary(bytes.length); }
        if (raw.indexOf(0) >= 0) return binary(bytes.length);
        if (truncated) {
            raw += "\n\n[Preview limited to 1 MiB. Save body for all received bytes.]";
            return new View(raw,raw,SyntaxConstants.SYNTAX_STYLE_NONE);
        }
        String trimmed = raw.stripLeading();
        if (type.contains("json") || trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try { return new View(raw,JSON.writerWithDefaultPrettyPrinter().writeValueAsString(JSON.readTree(raw)),SyntaxConstants.SYNTAX_STYLE_JSON); }
            catch (Exception ignored) { return new View(raw,raw,SyntaxConstants.SYNTAX_STYLE_JSON); }
        }
        if (type.contains("html")) return new View(raw,raw,SyntaxConstants.SYNTAX_STYLE_HTML);
        if (type.contains("xml") || trimmed.startsWith("<?xml")) {
            try { return new View(raw,prettyXml(raw),SyntaxConstants.SYNTAX_STYLE_XML); }
            catch (Exception ignored) { return new View(raw,raw,SyntaxConstants.SYNTAX_STYLE_XML); }
        }
        return new View(raw,raw,SyntaxConstants.SYNTAX_STYLE_NONE);
    }

    private static View binary(int size) {
        String text = "[Binary or unsupported text encoding · " + size + " bytes. Use Save body.]";
        return new View(text,text,SyntaxConstants.SYNTAX_STYLE_NONE);
    }

    static String prettyXml(String raw) throws Exception {
        var f = DocumentBuilderFactory.newInstance();
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        f.setFeature("http://xml.org/sax/features/external-general-entities",false);
        f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
        f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");
        f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
        f.setXIncludeAware(false); f.setExpandEntityReferences(false);
        var parser = f.newDocumentBuilder();
        parser.setErrorHandler(new DefaultHandler());
        var doc = parser.parse(new InputSource(new StringReader(raw)));
        var tf = TransformerFactory.newInstance();
        tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
        tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");
        tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET,"");
        var t = tf.newTransformer();
        t.setOutputProperty(OutputKeys.INDENT,"yes");
        t.setOutputProperty("{http://xml.apache.org/xslt}indent-amount","2");
        StringWriter out = new StringWriter();
        t.transform(new DOMSource(doc),new StreamResult(out));
        return out.toString();
    }
}
