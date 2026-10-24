package com.levviata.integratedntwiki.shell;

import com.levviata.integratedntwiki.WikiLog;

import com.levviata.integratedntwiki.IntegratedNTWiki;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * The browser's tab icon, turned into a Minecraft texture. The icon never changes (every page of the wiki has the same one), so it
 * is not fetched, not looked for in the page and not refreshed: it is the bundled {@value #RESOURCE}, decoded once into a
 * {@value FaviconSupport#SIZE}x{@value FaviconSupport#SIZE} tile by {@link FaviconSupport}. That also means no network request and no
 * extra read of the page's HTML on every load.
 * <p>
 * The tile is kept in a {@link FaviconStore} as its shared icon, so the lookup/fallback rules stay in one tested place. All methods
 * run on the render thread.
 */
public final class Favicons {
    /** The icon file, from the mod's resources (shared by every loader target). */
    public static final String RESOURCE = "/assets/integratedntwiki/wiki_favicon.png";

    private static final FaviconStore STORE = new FaviconStore();
    private static final AtomicInteger IDS = new AtomicInteger();
    private static int[] bundled; // the decoded tile; kept for the life of the game (re-seeded into the store after releaseAll)
    private static boolean bundledTried;
    private static Entry entry;

    /** What a tab keeps: a handle on the icon. */
    public static final class Entry {
        private final FaviconStore.Slot slot;

        private Entry(FaviconStore.Slot slot) {
            this.slot = slot;
        }
    }

    /** The registered texture of one slot (kept in {@link FaviconStore.Slot#handle}). */
    private record Gpu(Identifier id, DynamicTexture texture) {}

    private Favicons() {}

    /** The icon every tab shows. It has no pixels (nothing is drawn) only if the bundled file is missing or damaged, which is logged once. */
    public static Entry wiki() {
        if (entry == null || STORE.resolve(entry.slot) == null && bundledPixels() != null) {
            int[] pixels = bundledPixels();
            entry = new Entry(pixels == null ? STORE.request(RESOURCE, true, 0).slot() : STORE.seedShared(RESOURCE, pixels));
        }
        return entry;
    }

    /** The {@value FaviconSupport#SIZE}x{@value FaviconSupport#SIZE} ARGB pixels of the icon, row by row, or null if it could not be read. Do not modify. */
    public static int[] pixels() {
        return bundledPixels();
    }

    private static int[] bundledPixels() {
        if (bundledTried) return bundled;
        bundledTried = true;
        try (InputStream in = Favicons.class.getResourceAsStream(RESOURCE)) {
            if (in == null) throw new IOException("resource missing");
            bundled = FaviconSupport.decode(in.readNBytes(1 << 20));
        } catch (IOException | RuntimeException e) {
            WikiLog.warn("The bundled tab icon {} could not be read; tabs show no icon: {}", RESOURCE, e.toString());
        }
        return bundled;
    }

    /** Texture to draw for this icon, or null when there is nothing to draw. Render thread only. */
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

    /** Frees the icon texture (the browser window was closed). The next {@link #wiki()} makes it again from the decoded tile. */
    public static void releaseAll() {
        for (FaviconStore.Slot slot : STORE.clear()) {
            if (slot.handle instanceof Gpu gpu) Minecraft.getInstance().getTextureManager().release(gpu.id());
            slot.handle = null;
        }
        entry = null;
    }
}
