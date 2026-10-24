package com.levviata.integratedntwiki.compat;

import java.util.function.Supplier;

/** Stand-in for the 26.x {@code DynamicTexture}: a 1.12.2 dynamic texture whose pixels are a {@link NativeImage}. */
public final class DynamicTexture extends net.minecraft.client.renderer.texture.DynamicTexture {
    private final NativeImage image;

    public DynamicTexture(NativeImage image) {
        super(image.getWidth(), image.getHeight());
        this.image = image;
        image.data = getTextureData(); // writes go straight into the texture's own array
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
