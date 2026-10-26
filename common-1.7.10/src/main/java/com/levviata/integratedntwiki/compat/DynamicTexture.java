package com.levviata.integratedntwiki.compat;

import java.util.function.Supplier;

/**
 * Stand-in for the 26.x {@code DynamicTexture} on 1.7.10: a dynamic texture whose pixels are a {@link NativeImage}.
 * <p>
 * Unlike the copy shared with 1.12.2, the pixels the image already holds when the texture is made are kept. 26.x callers may fill the
 * image first and wrap it afterwards (the bundled tab icon does); replacing the image's array with the texture's own, zeroed one would
 * throw those pixels away and draw a transparent tile. After construction the image writes straight into the texture's array.
 */
public final class DynamicTexture extends net.minecraft.client.renderer.texture.DynamicTexture {
    private final NativeImage image;

    public DynamicTexture(NativeImage image) {
        super(image.getWidth(), image.getHeight());
        this.image = image;
        int[] own = getTextureData();
        int[] written = image.data;
        if (written != null && written != own) System.arraycopy(written, 0, own, 0, Math.min(written.length, own.length));
        image.data = own; // writes go straight into the texture's own array from here on
    }

    public DynamicTexture(Supplier<String> label, NativeImage image) {
        this(image);
    }

    public NativeImage getPixels() {
        return image;
    }

    public void upload() {
        updateDynamicTexture();
    }
}
