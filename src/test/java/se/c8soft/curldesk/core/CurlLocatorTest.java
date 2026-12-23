package se.c8soft.curldesk.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.UUID;
import java.util.prefs.Preferences;
import static org.junit.jupiter.api.Assertions.*;

class CurlLocatorTest {
    @TempDir Path temp;
    private static Path javaExecutable() {
        return Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").startsWith("Windows")?"java.exe":"java");
    }
    @Test void priorityAndPlatformDefaults() {
        assertEquals("curl.exe",CurlLocator.resolve("","","Windows 11"));
        assertEquals("curl",CurlLocator.resolve("","","Linux"));
        assertEquals("/custom/curl",CurlLocator.resolve("","/custom/curl","Linux"));
        assertEquals("C:\\curl.exe",CurlLocator.resolve("C:\\curl.exe","/custom/curl","Windows 11"));
    }
    @Test void rejectsMissingRelativeAndDirectoryPath() {
        assertThrows(IllegalArgumentException.class,()->CurlLocator.validatePath("curl"));
        assertThrows(IllegalArgumentException.class,()->CurlLocator.validatePath(temp.toString()));
        assertThrows(IllegalArgumentException.class,()->CurlLocator.validatePath(temp.resolve("missing.exe").toString()));
    }
    @Test void savesAndResetsUserPreference() throws Exception {
        // Isolated test node; never change the application's real preference.
        Preferences prefs=Preferences.userRoot().node("se/c8soft/curldesk-tests/"+UUID.randomUUID());
        try {
            String executable=javaExecutable().toString();
            CurlLocator.saveExecutable(prefs,executable);
            prefs.sync();
            assertEquals(executable,prefs.get(CurlLocator.PREFERENCE_KEY,""));
            assertThrows(IllegalArgumentException.class,()->CurlLocator.saveExecutable(prefs,"relative"));
            assertEquals(executable,prefs.get(CurlLocator.PREFERENCE_KEY,""));
            CurlLocator.saveExecutable(prefs,"");
            prefs.sync();
            assertEquals("",prefs.get(CurlLocator.PREFERENCE_KEY,""));
        } finally { prefs.removeNode(); Preferences.userRoot().flush(); }
    }
    @Test void probesNativeCurl() throws Exception {
        CurlProbe.Result result;
        try { result=CurlProbe.check(CurlLocator.defaultExecutable()); }
        catch (java.io.IOException ex) { Assumptions.assumeTrue(false,"Native curl unavailable"); return; }
        assertTrue(result.success(),result.message());
        assertTrue(result.message().startsWith("curl "));
    }
    @Test void probeRejectsNonCurlAndMissingExecutable() throws Exception {
        assertFalse(CurlProbe.check(javaExecutable().toString()).success());
        assertThrows(java.io.IOException.class,()->CurlProbe.check(temp.resolve("missing.exe").toString()));
    }
    @Test void executableWithSpaces() throws Exception {
        Assumptions.assumeFalse(System.getProperty("os.name").startsWith("Windows"),"Unix symlink fixture");
        Path dir=Files.createDirectories(temp.resolve("custom path"));
        Path exe=dir.resolve("curl");
        // Resolve native PATH on Unix without using a shell.
        Path installed=java.util.Arrays.stream(System.getenv("PATH").split(java.io.File.pathSeparator))
                .map(p->Path.of(p,"curl")).filter(Files::isExecutable).findFirst().orElse(null);
        Assumptions.assumeTrue(installed!=null,"Native curl unavailable");
        Files.createSymbolicLink(exe,installed.toAbsolutePath());
        assertEquals(exe.toString(),CurlLocator.validatePath(exe.toString()));
        assertTrue(CurlProbe.check(exe.toString()).success());
    }
}
