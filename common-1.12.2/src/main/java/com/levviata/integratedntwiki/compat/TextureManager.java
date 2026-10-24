package com.levviata.integratedntwiki.compat;

/** The two texture-manager calls of 26.x the shared sources make ({@code register} / {@code release}) on 1.12.2's manager. */
public final class TextureManager {
    private final net.minecraft.client.renderer.texture.TextureManager manager;

    TextureManager(net.minecraft.client.renderer.texture.TextureManager manager) {
        this.manager = manager;
    }

    public void register(Identifier id, DynamicTexture texture) {
        manager.loadTexture(id, texture);
    }

    public void release(Identifier id) {
        manager.deleteTexture(id);
    }
}
