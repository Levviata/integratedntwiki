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
final class WikiCookies {
    private static final URI SITE = URI.create("https://nucleartech.wiki/");
    private static final long FALLBACK_AGE = 30L * 24 * 3600;
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("integratedntwiki-cookies.txt");
    private static final Path STATE = FMLPaths.CONFIGDIR.get().resolve("integratedntwiki-state.properties");
    private static final String NOTICE_KEY = "cacheNoticeShown";

    private WikiCookies() {}

    static void load(CookieManager manager) {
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
            Files.write(FILE, lines);
        } catch (IOException e) {
            IntegratedNTWiki.LOGGER.warn("Could not cache wiki cookies", e);
        }
    }

    static void delete() {
        try {
            Files.deleteIfExists(FILE);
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
