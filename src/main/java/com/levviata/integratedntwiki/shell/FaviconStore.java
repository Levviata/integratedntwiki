package com.levviata.integratedntwiki.shell;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The favicon cache and its fallback rule. Pure (no Minecraft or network types) so the policy can be tested.
 * <p>
 * Every NTM Wiki page uses the same icon, but the server does not always answer {@code /favicon.ico} (an intermittent 404).
 * So the <b>first icon successfully obtained from the wiki becomes the shared icon</b>: it is shown for every page and tab
 * whose own icon is missing, still loading or failed, and once it exists no further request is made for a page that
 * declares no icon (so no further failures are produced either). Until a shared icon exists, a failed request may be
 * retried after {@link #RETRY_MILLIS}, never more often.
 */
public final class FaviconStore {
    public static final long RETRY_MILLIS = 30_000;

    /** One icon: its pixels once fetched, or a failure. {@link #handle} is the owner's (GPU) data, opaque here. */
    public static final class Slot {
        public final String url;
        final int generation;
        private volatile int[] pixels;
        private volatile boolean failed;
        private volatile long failedAt;
        public Object handle;

        Slot(String url, int generation) {
            this.url = url;
            this.generation = generation;
        }

        public int[] pixels() { return pixels; }
        public boolean failed() { return failed; }
    }

    /** @param fetch true if the caller must start downloading {@code slot} now */
    public record Lookup(Slot slot, boolean fetch) {}

    private final Map<String, Slot> cache = new HashMap<>();
    private Slot shared;
    private int generation;

    /**
     * @param declared whether the page itself names this icon; if not, the URL is only a guess ({@code /favicon.ico})
     *                 and is not requested at all once a shared icon exists
     */
    public synchronized Lookup request(String url, boolean declared, long now) {
        Slot cached = cache.get(url);
        if (cached != null) {
            boolean retry = cached.failed && shared == null && now - cached.failedAt >= RETRY_MILLIS;
            if (retry) {
                cached.failed = false;
                return new Lookup(cached, true);
            }
            return new Lookup(cached, false);
        }
        if (!declared && shared != null) return new Lookup(shared, false);
        Slot slot = new Slot(url, generation);
        cache.put(url, slot);
        return new Lookup(slot, true);
    }

    /** @param fromWiki the icon came from the wiki's own host (an allowed image-only host never becomes the shared icon) */
    public synchronized void succeeded(Slot slot, int[] pixels, boolean fromWiki) {
        if (slot.generation != generation) return; // the store was cleared while this was downloading
        slot.pixels = pixels;
        slot.failed = false;
        if (fromWiki && shared == null) shared = slot;
    }

    public synchronized void failed(Slot slot, long now) {
        if (slot.generation != generation) return;
        slot.failedAt = now;
        slot.failed = true;
    }

    /** The slot to draw for {@code own}: itself when it has pixels, otherwise the shared icon (which may be null). */
    public synchronized Slot resolve(Slot own) {
        if (own != null && own.pixels != null) return own;
        return shared != null && shared.pixels != null ? shared : null;
    }

    /**
     * Installs an icon that is known up front (the one bundled with the mod) as the shared icon; every lookup then falls back to it.
     * It replaces nothing that was fetched: a store that is seeded is never asked to fetch.
     */
    public synchronized Slot seedShared(String name, int[] pixels) {
        Slot slot = new Slot(name, generation);
        slot.pixels = pixels;
        cache.put(name, slot);
        shared = slot;
        return slot;
    }

    public synchronized boolean hasShared() {
        return shared != null;
    }

    /** Forgets everything (the window closed) and returns the slots whose GPU data the caller must release. */
    public synchronized List<Slot> clear() {
        List<Slot> all = new ArrayList<>(cache.values());
        cache.clear();
        shared = null;
        generation++;
        return all;
    }
}
