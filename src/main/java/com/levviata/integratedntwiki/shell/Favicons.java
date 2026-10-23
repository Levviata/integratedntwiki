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
 * <p>
 * Which icon a tab shows, and the fallback to the first icon the wiki ever delivered, is decided by {@link FaviconStore}.
 * All methods except the fetch itself run on the render thread.
 */
public final class Favicons {
    private static final int MAX_BYTES = 1 << 20, MAX_REDIRECTS = 3, ATTEMPTS = 2;
    private static final long RETRY_DELAY_MILLIS = 1500;
    private static final FaviconStore STORE = new FaviconStore();
    private static final AtomicInteger IDS = new AtomicInteger();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "NTWiki-Favicon");
        t.setDaemon(true);
        return t;
    });
    private static HttpClient http;

    /** What a tab keeps: a handle on one cached icon. It stays valid when the icon fails; drawing then uses the shared icon. */
    public static final class Entry {
        private final FaviconStore.Slot slot;

        private Entry(FaviconStore.Slot slot) {
            this.slot = slot;
        }
    }

    /** The registered texture of one slot (kept in {@link FaviconStore.Slot#handle}). */
    private record Gpu(Identifier id, DynamicTexture texture) {}

    private Favicons() {}

    /**
     * The icon for this URL; fetched at most once (and not at all when the page declares no icon and the wiki's
     * icon is already known).
     * @param declared whether the page names this icon itself; false means {@code url} is only the {@code /favicon.ico} guess
     */
    public static Entry request(String url, boolean declared) {
        FaviconStore.Lookup lookup = STORE.request(url, declared, System.currentTimeMillis());
        if (lookup.fetch()) {
            if (WikiUrls.isAllowed(url, Kind.IMAGE)) POOL.execute(() -> fetch(lookup.slot()));
            else {
                IntegratedNTWiki.LOGGER.info("Favicon not allowed: {}", url);
                STORE.failed(lookup.slot(), Long.MAX_VALUE / 2); // never retried
            }
        }
        return new Entry(lookup.slot());
    }

    private static void fetch(FaviconStore.Slot slot) {
        String url = slot.url;
        IOException last = null;
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            try {
                byte[] data = download(url);
                int[] pixels = FaviconSupport.decode(data);
                STORE.succeeded(slot, pixels, isWikiHost(url));
                return;
            } catch (IOException | RuntimeException e) {
                last = e instanceof IOException io ? io : new IOException(e);
                if (STORE.hasShared()) break; // the wiki's icon is already known: nothing to gain from retrying
                if (attempt < ATTEMPTS) {
                    try {
                        Thread.sleep(RETRY_DELAY_MILLIS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        STORE.failed(slot, System.currentTimeMillis());
        // Quiet once the wiki icon is known (the shared icon is shown instead), informative until then.
        if (STORE.hasShared()) IntegratedNTWiki.LOGGER.debug("No favicon from {}: {}", url, String.valueOf(last));
        else IntegratedNTWiki.LOGGER.info("No favicon from {} (retrying later, no icon shown until one loads): {}", url, String.valueOf(last));
    }

    private static boolean isWikiHost(String url) {
        try {
            return WikiUrls.WIKI_HOST.equalsIgnoreCase(URI.create(url).getHost());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static byte[] download(String url) throws IOException, InterruptedException {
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
                return data;
            }
        }
        throw new IOException("too many redirects");
    }

    /** Texture to draw for this icon: its own, else the wiki's shared icon, else null (nothing loaded yet). Render thread only. */
    public static Identifier texture(Entry entry) {
        FaviconStore.Slot slot = STORE.resolve(entry == null ? null : entry.slot);
        if (slot == null) return null;
        if (slot.handle == null) {
            int[] argb = slot.pixels();
            int size = FaviconSupport.SIZE;
            NativeImage image = new NativeImage(NativeImage.Format.RGBA, size, size, false);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int p = argb[y * size + x];
                    image.setPixelABGR(x, y, (p & 0xFF00FF00) | ((p >> 16) & 0xFF) | ((p & 0xFF) << 16));
                }
            }
            Identifier id = Identifier.fromNamespaceAndPath(IntegratedNTWiki.MODID, "dynamic/favicon/" + IDS.incrementAndGet());
            DynamicTexture texture = new DynamicTexture(id::toString, image);
            Minecraft.getInstance().getTextureManager().register(id, texture);
            texture.upload();
            slot.handle = new Gpu(id, texture);
        }
        return ((Gpu) slot.handle).id();
    }

    /** Frees every icon texture, the shared one included (the browser window was closed). */
    public static void releaseAll() {
        for (FaviconStore.Slot slot : STORE.clear()) {
            if (slot.handle instanceof Gpu gpu) Minecraft.getInstance().getTextureManager().release(gpu.id());
            slot.handle = null;
        }
    }
}
