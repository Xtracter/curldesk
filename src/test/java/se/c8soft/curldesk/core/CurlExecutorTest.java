package se.c8soft.curldesk.core;

import com.sun.net.httpserver.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import se.c8soft.curldesk.model.*;
import javax.net.ssl.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class CurlExecutorTest {
    @TempDir Path temp;
    HttpServer server;
    ExecutorService pool;
    String base;
    CurlExecutor executor;

    @BeforeEach void start() throws Exception {
        Process version;
        try { version = new ProcessBuilder(CurlLocator.executable(),"--version").redirectOutput(ProcessBuilder.Redirect.DISCARD).start(); }
        catch (java.io.IOException ex) { Assumptions.assumeTrue(false,"Native curl not installed"); return; }
        Assumptions.assumeTrue(version.waitFor()==0,"Native curl not usable");
        executor=new CurlExecutor();
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        pool=Executors.newVirtualThreadPerTaskExecutor(); server.setExecutor(pool);
        server.createContext("/echo", e -> {
            try {
                byte[] body=e.getRequestBody().readAllBytes();
                e.getResponseHeaders().set("X-Method",e.getRequestMethod());
                e.getResponseHeaders().set("X-Received",Objects.toString(e.getRequestHeaders().getFirst("X-Test"),""));
                e.getResponseHeaders().set("X-Auth",Objects.toString(e.getRequestHeaders().getFirst("Authorization"),""));
                e.getResponseHeaders().set("Content-Type","application/octet-stream");
                if(e.getRequestMethod().equals("HEAD")) e.sendResponseHeaders(200,-1);
                else { e.sendResponseHeaders(200,body.length); e.getResponseBody().write(body); }
            } finally { e.close(); }
        });
        server.createContext("/digest",e -> {
            try {
                String authorization = e.getRequestHeaders().getFirst("Authorization");
                if (authorization == null || !authorization.startsWith("Digest ")) {
                    e.getResponseHeaders().set("WWW-Authenticate","Digest realm=\"CurlDesk\", nonce=\"test-nonce\", qop=\"auth\", algorithm=MD5");
                    e.sendResponseHeaders(401,-1);
                } else {
                    e.sendResponseHeaders(204,-1);
                }
            } finally { e.close(); }
        });
        server.createContext("/missing",e -> { e.sendResponseHeaders(404,-1); e.close(); });
        server.createContext("/redirect",e -> { e.getResponseHeaders().set("Location","/missing"); e.sendResponseHeaders(302,-1); e.close(); });
        server.createContext("/slow",e -> {
            try { Thread.sleep(8000); e.sendResponseHeaders(200,-1); }
            catch(InterruptedException ex) { Thread.currentThread().interrupt(); }
            finally { e.close(); }
        });
        server.start(); base="http://127.0.0.1:"+server.getAddress().getPort();
    }
    @AfterEach void stop() { if(server!=null)server.stop(0); if(pool!=null) pool.shutdownNow(); }

    CurlRequest req(String method,String path,List<String> headers,byte[] body,CurlRequest.Auth auth,boolean follow) {
        return new CurlRequest(method,base+path,headers,body,null,auth,CurlRequest.Tls.defaults(),follow,15);
    }
    CurlResponse run(CurlRequest req) throws Exception { return executor.execute(req,new Cancellation()); }
    @Test void postBodyAndHeaderRoundTrip() throws Exception {
        byte[] bytes="@not-a-file\n{\"test\":\"åäö\"}".getBytes(StandardCharsets.UTF_8);
        var r=run(req("POST","/echo",List.of("X-Test: value \"quote\" \\ slash"),bytes,CurlRequest.Auth.none(),false));
        assertEquals(0,r.exitCode()); assertEquals(200,r.status());
        assertArrayEquals(bytes,r.body()); assertTrue(r.headers().contains("value \"quote\" \\ slash"));
        assertTrue(r.headers().toLowerCase(Locale.ROOT).contains("x-method: post"));
    }
    @Test void binaryFile() throws Exception {
        Path f=Files.write(temp.resolve("binary file.dat"),new byte[]{0,1,-1,13,10});
        var r=run(new CurlRequest("PUT",base+"/echo",List.of(),null,f,CurlRequest.Auth.none(),CurlRequest.Tls.defaults(),false,15));
        assertEquals(200,r.status()); assertArrayEquals(Files.readAllBytes(f),r.body());
    }
    @Test void authAndHead() throws Exception {
        var a=new CurlRequest.Auth(CurlRequest.AuthType.BASIC,"fred","a\"b\\c");
        var r=run(req("HEAD","/echo",List.of(),null,a,false));
        assertEquals(200,r.status()); assertEquals(0,r.body().length);
        String expected=Base64.getEncoder().encodeToString("fred:a\"b\\c".getBytes(StandardCharsets.UTF_8));
        assertTrue(r.headers().contains("Basic "+expected));
        var b=run(req("GET","/echo",List.of(),null,new CurlRequest.Auth(CurlRequest.AuthType.BEARER,"","secret-123"),false));
        assertTrue(b.headers().contains("Bearer secret-123"));
        assertFalse(a.toString().contains("a\"b"));
    }
    @Test void redirectsAndHttpError() throws Exception {
        assertEquals(302,run(req("GET","/redirect",List.of(),null,CurlRequest.Auth.none(),false)).status());
        var r=run(req("GET","/redirect",List.of(),null,CurlRequest.Auth.none(),true));
        assertEquals(404,r.status()); assertEquals(0,r.exitCode());
    }
    @Test void digestChallenge() throws Exception {
        var auth=new CurlRequest.Auth(CurlRequest.AuthType.DIGEST,"fred","test-password");
        var r=run(req("GET","/digest",List.of(),null,auth,false));
        assertEquals(204,r.status()); assertEquals(0,r.exitCode());
    }
    @Test void preCancelledRequest() throws Exception {
        var token=new Cancellation(); token.cancel();
        assertTrue(executor.execute(req("GET","/echo",List.of(),null,CurlRequest.Auth.none(),false),token).cancelled());
    }
    @Test void nativeTimeout() throws Exception {
        var r=run(new CurlRequest("GET",base+"/slow",List.of(),null,null,CurlRequest.Auth.none(),CurlRequest.Tls.defaults(),false,1));
        assertEquals(28,r.exitCode());
    }
    @Test void cancellation() throws Exception {
        var token=new Cancellation();
        try(var task=Executors.newVirtualThreadPerTaskExecutor()) {
            Future<CurlResponse> future=task.submit(()->executor.execute(req("GET","/slow",List.of(),null,CurlRequest.Auth.none(),false),token));
            Thread.sleep(300); token.cancel();
            assertTrue(future.get(4,TimeUnit.SECONDS).cancelled());
        }
    }
    @Test void tlsTrustAndInsecure() throws Exception {
        Path store=temp.resolve("test.p12"), pem=temp.resolve("test.pem");
        String keytool=Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").startsWith("Windows")?"keytool.exe":"keytool").toString();
        keytool(keytool,"-genkeypair","-alias","localhost","-keyalg","RSA","-keysize","2048","-validity","2","-dname","CN=localhost","-ext","SAN=DNS:localhost,IP:127.0.0.1","-storetype","PKCS12","-keystore",store.toString(),"-storepass","changeit","-keypass","changeit");
        keytool(keytool,"-exportcert","-rfc","-alias","localhost","-keystore",store.toString(),"-storepass","changeit","-file",pem.toString());
        KeyStore ks=KeyStore.getInstance("PKCS12");
        try(var in=Files.newInputStream(store)){ks.load(in,"changeit".toCharArray());}
        var km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()); km.init(ks,"changeit".toCharArray());
        SSLContext ssl=SSLContext.getInstance("TLS"); ssl.init(km.getKeyManagers(),null,null);
        var https=HttpsServer.create(new InetSocketAddress("127.0.0.1",0),0); https.setHttpsConfigurator(new HttpsConfigurator(ssl));
        https.createContext("/",e->{e.sendResponseHeaders(204,-1); e.close();}); https.start();
        try {
            String address="https://127.0.0.1:"+https.getAddress().getPort()+"/";
            var trusted=new CurlRequest.Tls(true,pem,null,null);
            assertNotEquals(0,run(tlsReq(address,CurlRequest.Tls.defaults())).exitCode());
            assertEquals(204,run(tlsReq(address,trusted)).status());
            assertEquals(204,run(tlsReq(address,new CurlRequest.Tls(false,null,null,null))).status());
        } finally { https.stop(0); }
    }
    private static CurlRequest tlsReq(String url,CurlRequest.Tls tls) {
        return new CurlRequest("GET",url,List.of(),null,null,CurlRequest.Auth.none(),tls,false,10);
    }
    private static void keytool(String... args) throws Exception {
        var p=new ProcessBuilder(args).redirectErrorStream(true).start();
        String out=new String(p.getInputStream().readAllBytes(),StandardCharsets.UTF_8);
        assertEquals(0,p.waitFor(),out);
    }
}
