package com.levviata.integratedntwiki.compat;

/**
 * Stand-in for the 26.x {@code NativeImage}: a pixel grid that is the backing array of a 1.12.2 dynamic texture (ARGB ints),
 * written with the ABGR/RGBA values the shared code computes for 26.x.
 */
public final class NativeImage {
    public enum Format { RGBA }

    private final int width, height;
    int[] data;

    public NativeImage(Format format, int width, int height, boolean zero) {
        this.width = width;
        this.height = height;
        this.data = new int[width * height];
    }

    public int getWidth() { return width; }
    public int getHeight() { return height; }

    /** Pixel as 0xAABBGGRR (26.x's native order). */
    public void setPixelABGR(int x, int y, int abgr) {
        data[y * width + x] = (abgr & 0xFF00FF00) | ((abgr >> 16) & 0xFF) | ((abgr & 0xFF) << 16);
    }

    public void setPixelRGBA(int x, int y, int abgr) {
        setPixelABGR(x, y, abgr);
    }
}
