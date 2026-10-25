package com.levviata.integratedntwiki.compat;

import java.util.function.Supplier;

/** Stand-in for the 26.x {@code DynamicTexture}: a 1.12.2 dynamic texture whose pixels are a {@link NativeImage}. */
public final class DynamicTexture extends net.minecraft.client.renderer.texture.DynamicTexture {
    private final NativeImage image;

    public DynamicTexture(NativeImage image) {
        super(image.getWidth(), image.getHeight());
        this.image = image;
        int[] own = getTextureData();
        System.arraycopy(image.data, 0, own, 0, Math.min(image.data.length, own.length)); // pixels written before the texture existed (tab icon) are kept
        image.data = own; // later writes go straight into the texture's own array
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
