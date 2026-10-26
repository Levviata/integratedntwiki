package com.levviata.integratedntwiki.compat;

import java.util.function.Supplier;

/** Stand-in for the 26.x {@code DynamicTexture}: a 1.12.2 dynamic texture whose pixels are a {@link NativeImage}. */
public final class DynamicTexture extends net.minecraft.client.renderer.texture.DynamicTexture {
    private final NativeImage image;

    public DynamicTexture(NativeImage image) {
        super(image.getWidth(), image.getHeight());
        this.image = image;
        int[] own = getTextureData();
        int[] written = image.data;
        // keep pixels written before the texture was made (the bundled tab icon fills the image first and wraps it afterwards)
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
