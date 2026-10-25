package com.levviata.integratedntwiki.wiki;

import com.levviata.integratedntwiki.IntegratedNTWiki;
import java.io.IOException;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import net.neoforged.fml.loading.FMLPaths;

/** Persists wiki login cookies (never the password) and the one-time "not cached" notice flag. */
public final class WikiCookies {
    private static final URI SITE = URI.create("https://nucleartech.wiki/");
    private static final long FALLBACK_AGE = 30L * 24 * 3600;
    private static final String FILE_NAME = "integratedntwiki-cookies.txt";
    /** Login cookies live in the user's own data folder, never inside .minecraft (config/ gets shared with modpacks and bug reports). */
    private static final Path FILE = userDataDir().resolve(FILE_NAME);
    private static final Path LEGACY_FILE = FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
    private static final Path STATE = FMLPaths.CONFIGDIR.get().resolve("integratedntwiki-state.properties");
    private static final String NOTICE_KEY = "cacheNoticeShown";

    private WikiCookies() {}

    /** %APPDATA% on Windows, ~/Library/Application Support on macOS, $XDG_DATA_HOME or ~/.local/share elsewhere. */
    private static Path userDataDir() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        String home = System.getProperty("user.home", ".");
        Path base;
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            base = Path.of(appData != null && !appData.isBlank() ? appData : home);
        } else if (os.contains("mac")) {
            base = Path.of(home, "Library", "Application Support");
        } else {
            String xdg = System.getenv("XDG_DATA_HOME");
            base = xdg != null && !xdg.isBlank() ? Path.of(xdg) : Path.of(home, ".local", "share");
        }
        return base.resolve("integratedntwiki");
    }

    /**
     * Called once when the mod starts (not only when a login happens): a cookie file left in config/ by an older version is moved out
     * of there, or just removed if the new one exists. config/ is the folder that gets shared by accident.
     */
    public static void relocateLegacyFile() {
        migrateLegacy();
    }

    private static void migrateLegacy() {
        try {
            if (!Files.exists(LEGACY_FILE)) return;
            if (!Files.exists(FILE)) {
                Files.createDirectories(FILE.getParent());
                Files.move(LEGACY_FILE, FILE);
                restrict(FILE);
            } else {
                Files.delete(LEGACY_FILE);
            }
        } catch (IOException | RuntimeException e) {
            IntegratedNTWiki.LOGGER.warn("Could not move the cached wiki cookies out of the config folder", e);
        }
    }

    /** Owner-only access where the file system supports POSIX permissions (best effort). */
    private static void restrict(Path file) {
        try {
            Files.setPosixFilePermissions(file, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows: the user profile folder is already private to the user
        }
    }

    /** One cached login cookie: the name, the value and how many seconds it lives from now. */
    public record Cached(String name, String value, long ageSeconds) {}

    /** The cookies saved by an earlier login (none when caching is off or there is no file). Used to log in again without a password. */
    public static List<Cached> cached() {
        List<Cached> out = new ArrayList<>();
        if (!com.levviata.integratedntwiki.config.WikiConfig.CACHE_LOGIN_COOKIE.get()) return out;
        migrateLegacy();
        if (!Files.exists(FILE)) return out;
        try {
            for (String line : Files.readAllLines(FILE)) {
                String[] f = line.split("\t", 3);
                if (f.length < 3) continue;
                out.add(new Cached(f[0], f[1], Long.parseLong(f[2])));
            }
        } catch (IOException | RuntimeException e) {
            IntegratedNTWiki.LOGGER.warn("Could not read cached wiki cookies", e);
            out.clear();
        }
        return out;
    }

    static void load(CookieManager manager) {
        migrateLegacy();
        if (!Files.exists(FILE)) return;
        try {
            for (String line : Files.readAllLines(FILE)) {
                String[] f = line.split("\t", 3);
                if (f.length < 3) continue;
                HttpCookie cookie = new HttpCookie(f[0], f[1]);
                cookie.setMaxAge(Long.parseLong(f[2]));
                cookie.setPath("/");
                cookie.setDomain(SITE.getHost());
                manager.getCookieStore().add(SITE, cookie);
            }
        } catch (IOException | RuntimeException e) {
            IntegratedNTWiki.LOGGER.warn("Could not read cached wiki cookies", e);
        }
    }

    static void save(CookieManager manager) {
        List<String> lines = new ArrayList<>();
        for (HttpCookie c : manager.getCookieStore().getCookies()) {
            long age = c.getMaxAge() > 0 ? c.getMaxAge() : FALLBACK_AGE;
            lines.add(c.getName() + "\t" + c.getValue() + "\t" + age);
        }
        try {
            Files.createDirectories(FILE.getParent());
            Files.write(FILE, lines);
            restrict(FILE);
        } catch (IOException e) {
            IntegratedNTWiki.LOGGER.warn("Could not cache wiki cookies", e);
        }
    }

    static void delete() {
        try {
            Files.deleteIfExists(FILE);
            Files.deleteIfExists(LEGACY_FILE);
        } catch (IOException e) {
            IntegratedNTWiki.LOGGER.warn("Could not delete cached wiki cookies", e);
        }
    }

    /** True exactly once, ever: the first time it is called. */
    static boolean consumeNoticeOnce() {
        Properties state = new Properties();
        try {
            if (Files.exists(STATE)) state.load(Files.newBufferedReader(STATE));
            if (state.containsKey(NOTICE_KEY)) return false;
            state.setProperty(NOTICE_KEY, "true");
            state.store(Files.newBufferedWriter(STATE), "IntegratedNTWiki state");
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
