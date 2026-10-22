package com.levviata.integratedntwiki.shell;

import com.levviata.integratedntwiki.IntegratedNTWiki;
import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.browser.WikiUrls.Kind;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Downloads page icons and turns them into Minecraft textures. This java-cef fork has no favicon callback, so the
 * icon is fetched here, outside Chromium: only URLs {@link WikiUrls} allows for images, no cookies, redirects
 * re-checked one by one, a hard size limit, and a short timeout. Bytes are decoded by {@link FaviconSupport}.
 * All methods except the fetch itself run on the render thread.
 */
public final class Favicons {
    private static final int MAX_BYTES = 1 << 20, MAX_REDIRECTS = 3;
    private static final Map<String, Entry> CACHE = new ConcurrentHashMap<>();
    private static final AtomicInteger IDS = new AtomicInteger();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "NTWiki-Favicon");
        t.setDaemon(true);
        return t;
    });
    private static HttpClient http;

    public static final class Entry {
        private volatile int[] pixels;
        private Identifier id;
        private DynamicTexture texture;
        private Entry() {}
    }

    private Favicons() {}

    /** The (possibly still loading, possibly failed) icon for this URL; fetched at most once. */
    public static Entry request(String url) {
        Entry cached = CACHE.get(url);
        if (cached != null) return cached;
        Entry entry = new Entry();
        CACHE.put(url, entry);
        if (WikiUrls.isAllowed(url, Kind.IMAGE)) POOL.execute(() -> fetch(url, entry));
        else IntegratedNTWiki.LOGGER.info("Favicon not allowed: {}", url);
        return entry;
    }

    private static void fetch(String url, Entry entry) {
        try {
            if (http == null) {
                http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
                        .connectTimeout(Duration.ofSeconds(5)).build();
            }
            String current = url;
            for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
                if (!WikiUrls.isAllowed(current, Kind.IMAGE)) throw new IOException("redirected outside the allowed hosts: " + current);
                HttpRequest request = HttpRequest.newBuilder(URI.create(current)).timeout(Duration.ofSeconds(8))
                        .header("User-Agent", "IntegratedNTWiki/1").GET().build();
                HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream body = response.body()) {
                    int status = response.statusCode();
                    if (status >= 300 && status < 400) {
                        String location = response.headers().firstValue("Location").orElseThrow(() -> new IOException("redirect without Location"));
                        current = URI.create(current).resolve(location).toString();
                        continue;
                    }
                    if (status != 200) throw new IOException("HTTP " + status);
                    byte[] data = body.readNBytes(MAX_BYTES + 1);
                    if (data.length > MAX_BYTES) throw new IOException("icon too large");
                    entry.pixels = FaviconSupport.decode(data);
                    return;
                }
            }
            throw new IOException("too many redirects");
        } catch (IOException | RuntimeException e) {
            IntegratedNTWiki.LOGGER.info("No favicon from {}: {}", url, e.toString());
            // Do not permanently poison the cache after a transient 404/network failure.
            CACHE.remove(url, entry);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Texture to draw for this icon, or null while it is loading or if it failed. Render thread only. */
    public static Identifier texture(Entry entry) {
        if (entry == null) return null;
        if (entry.texture == null) {
            int[] argb = entry.pixels;
            if (argb == null) return null;
            int size = FaviconSupport.SIZE;
            NativeImage image = new NativeImage(NativeImage.Format.RGBA, size, size, false);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int p = argb[y * size + x];
                    image.setPixelABGR(x, y, (p & 0xFF00FF00) | ((p >> 16) & 0xFF) | ((p & 0xFF) << 16));
                }
            }
            entry.id = Identifier.fromNamespaceAndPath(IntegratedNTWiki.MODID, "dynamic/favicon/" + IDS.incrementAndGet());
            entry.texture = new DynamicTexture(entry.id::toString, image);
            Minecraft.getInstance().getTextureManager().register(entry.id, entry.texture);
            entry.texture.upload();
        }
        return entry.id;
    }

    /** Frees every icon texture (the browser window was closed). */
    public static void releaseAll() {
        for (Entry e : CACHE.values()) {
            if (e.texture != null) Minecraft.getInstance().getTextureManager().release(e.id);
            e.texture = null;
        }
        CACHE.clear();
    }
}
