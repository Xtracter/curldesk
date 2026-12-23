package se.c8soft.curldesk.core;

import java.util.Locale;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import java.nio.file.*;

public final class CurlLocator {
    public static final String PROPERTY = "curldesk.curl";
    static final String PREFERENCE_KEY = "curlExecutable";
    private CurlLocator() {}

    public static String executable() {
        String override = override();
        if (!override.isBlank()) return override;
        return resolve("",savedExecutable(),System.getProperty("os.name"));
    }
    public static String override() {
        String value=System.getProperty(PROPERTY);
        return value==null?"":value;
    }
    public static String defaultExecutable() {
        return resolve("","",System.getProperty("os.name"));
    }
    static String resolve(String override,String saved,String os) {
        if (override!=null && !override.isBlank()) return override;
        if (saved!=null && !saved.isBlank()) return saved;
        return os.toLowerCase(Locale.ROOT).startsWith("windows") ? "curl.exe" : "curl";
    }

    private static Preferences preferences() {
        return Preferences.userRoot().node("se/c8soft/curldesk");
    }
    public static String savedExecutable() {
        return preferences().get(PREFERENCE_KEY,"");
    }
    public static void saveExecutable(String input) throws BackingStoreException {
        saveExecutable(preferences(),input);
    }
    static void saveExecutable(Preferences prefs,String input) throws BackingStoreException {
        // Empty means platform default via PATH. Never silently fall back for an invalid custom path.
        String value=input.isEmpty()?"":validatePath(input);
        if (value.length()>Preferences.MAX_VALUE_LENGTH)
            throw new IllegalArgumentException("The executable path is too long.");
        String previous=prefs.get(PREFERENCE_KEY,null);
        if (value.isEmpty()) prefs.remove(PREFERENCE_KEY);
        else prefs.put(PREFERENCE_KEY,value);
        try {
            prefs.flush();
        } catch (BackingStoreException ex) {
            if (previous==null) prefs.remove(PREFERENCE_KEY);
            else prefs.put(PREFERENCE_KEY,previous);
            throw ex;
        }
    }

    public static String validatePath(String input) {
        Path path;
        try { path=Path.of(input); }
        catch (InvalidPathException ex) { throw new IllegalArgumentException("Enter a valid executable file path."); }
        if (!path.isAbsolute()) throw new IllegalArgumentException("Enter an absolute path to the curl executable.");
        // Do not normalize '..': a preceding symlink may change its filesystem meaning.
        if (!Files.isRegularFile(path) || !Files.isExecutable(path))
            throw new IllegalArgumentException("The selected file is missing or is not executable.");
        if (System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows")
                && !path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".exe"))
            throw new IllegalArgumentException("On Windows, select a curl .exe file.");
        return path.toString();
    }
}
