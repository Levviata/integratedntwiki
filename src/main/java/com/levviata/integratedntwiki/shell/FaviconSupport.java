package com.levviata.integratedntwiki.shell;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Iterator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;

/**
 * Finds and decodes a page's icon. Pure (no Minecraft or CEF types).
 * The bundled java-cef fork has no favicon callback, so the icon URL is read from the page's {@code <link rel="icon">}
 * and the bytes (PNG, GIF, JPEG or ICO with PNG or BMP images) are decoded into a {@value #SIZE}x{@value #SIZE} ARGB tile.
 * Every limit below exists because the bytes come from the network: sizes are checked before pixels are allocated.
 */
public final class FaviconSupport {
    public static final int SIZE = 16;
    private static final int MAX_DIMENSION = 512;
    private static final int MAX_ICO_ENTRIES = 64;
    private static final Pattern LINK = Pattern.compile("<link\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern REL = Pattern.compile("\\brel\\s*=\\s*([\"'])(.*?)\\1", Pattern.CASE_INSENSITIVE);
    private static final Pattern HREF = Pattern.compile("\\bhref\\s*=\\s*([\"'])(.*?)\\1", Pattern.CASE_INSENSITIVE);

    private FaviconSupport() {}

    /** The absolute icon URL the page declares, or {@code /favicon.ico} on its origin; null if the page URL is unusable. */
    public static String findIconUrl(String html, String pageUrl) {
        String declared = declaredIconUrl(html, pageUrl);
        return declared != null ? declared : fallbackIconUrl(pageUrl);
    }

    /** {@code /favicon.ico} on the page's origin (a guess: the page does not name an icon); null if the page URL is unusable. */
    public static String fallbackIconUrl(String pageUrl) {
        try {
            URI page = new URI(pageUrl);
            if (page.getScheme() == null || page.getHost() == null) return null;
            return page.resolve("/favicon.ico").toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** The absolute icon URL the page's {@code <link rel="icon">} names, or null if it names none (or the page URL is unusable). */
    public static String declaredIconUrl(String html, String pageUrl) {
        URI page;
        try {
            page = new URI(pageUrl);
        } catch (Exception e) {
            return null;
        }
        if (page.getScheme() == null || page.getHost() == null) return null;
        if (html != null) {
            Matcher links = LINK.matcher(html.length() > 65536 ? html.substring(0, 65536) : html);
            while (links.find()) {
                String tag = links.group();
                Matcher rel = REL.matcher(tag), href = HREF.matcher(tag);
                if (!rel.find() || !href.find()) continue;
                boolean icon = false;
                for (String token : rel.group(2).toLowerCase(Locale.ROOT).trim().split("\\s+")) icon |= token.equals("icon");
                if (!icon) continue;
                try {
                    return page.resolve(href.group(2).trim().replace("&amp;", "&")).toString();
                } catch (IllegalArgumentException ignored) {
                    // try the next candidate
                }
            }
        }
        return null;
    }

    /** @return {@code SIZE*SIZE} ARGB pixels, row by row */
    public static int[] decode(byte[] data) throws IOException {
        if (data.length < 8) throw new IOException("too short");
        Image image = isIco(data) ? decodeIco(data) : decodeWithImageIo(data);
        return scale(image, SIZE);
    }

    private record Image(int w, int h, int[] argb) {}

    private static boolean isIco(byte[] d) {
        return d[0] == 0 && d[1] == 0 && d[2] == 1 && d[3] == 0;
    }

    private static boolean isPng(byte[] d, int off) {
        return off + 8 <= d.length && (d[off] & 0xFF) == 0x89 && d[off + 1] == 'P' && d[off + 2] == 'N' && d[off + 3] == 'G';
    }

    private static Image decodeWithImageIo(byte[] data) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException("unknown image format");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w > MAX_DIMENSION || h > MAX_DIMENSION) throw new IOException("bad size " + w + "x" + h);
                BufferedImage img = reader.read(0);
                int[] px = new int[w * h];
                img.getRGB(0, 0, w, h, px, 0, w);
                return new Image(w, h, px);
            } finally {
                reader.dispose();
            }
        }
    }

    private static Image decodeIco(byte[] d) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        int count = b.getShort(4) & 0xFFFF;
        if (count < 1 || count > MAX_ICO_ENTRIES || 6 + 16 * count > d.length) throw new IOException("bad ICO directory");
        int best = -1, bestW = 0;
        for (int i = 0; i < count; i++) {
            int e = 6 + 16 * i;
            int w = (d[e] & 0xFF) == 0 ? 256 : d[e] & 0xFF;
            int size = b.getInt(e + 8), off = b.getInt(e + 12);
            if (size <= 0 || off < 0 || (long) off + size > d.length) continue;
            // the smallest image that is at least SIZE wide, else the largest available
            boolean better = best < 0 || (bestW < SIZE ? w > bestW : (w >= SIZE && w < bestW));
            if (better) {
                best = i;
                bestW = w;
            }
        }
        if (best < 0) throw new IOException("no usable ICO entry");
        int e = 6 + 16 * best, size = b.getInt(e + 8), off = b.getInt(e + 12);
        byte[] payload = new byte[size];
        System.arraycopy(d, off, payload, 0, size);
        return isPng(payload, 0) ? decodeWithImageIo(payload) : decodeDib(payload);
    }

    /** An ICO's BMP image: a BITMAPINFOHEADER (height counts the colour bitmap plus the 1-bit AND mask) with no file header. */
    private static Image decodeDib(byte[] d) throws IOException {
        if (d.length < 40) throw new IOException("short DIB");
        ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        int header = b.getInt(0), w = b.getInt(4), h2 = b.getInt(8), bpp = b.getShort(14) & 0xFFFF, compression = b.getInt(16);
        int colors = b.getInt(32);
        int h = Math.abs(h2) / 2;
        if (header < 40 || header > d.length || compression != 0) throw new IOException("unsupported DIB");
        if (w <= 0 || h <= 0 || w > MAX_DIMENSION || h > MAX_DIMENSION) throw new IOException("bad DIB size");
        if (bpp != 32 && bpp != 24 && bpp != 8 && bpp != 4 && bpp != 1) throw new IOException("unsupported depth " + bpp);
        int paletteSize = bpp <= 8 ? (colors > 0 ? Math.min(colors, 1 << bpp) : 1 << bpp) : 0;
        int paletteAt = header, pixelsAt = header + paletteSize * 4;
        int stride = ((w * bpp + 31) / 32) * 4, maskStride = ((w + 31) / 32) * 4;
        int maskAt = pixelsAt + stride * h;
        if ((long) maskAt + (long) maskStride * h > d.length) {
            // a few writers omit the mask; tolerate that when the colour bitmap itself fits
            if (pixelsAt + stride * h > d.length) throw new IOException("truncated DIB");
            maskAt = -1;
        }
        int[] out = new int[w * h];
        boolean anyAlpha = false;
        for (int y = 0; y < h; y++) {
            int row = pixelsAt + (h - 1 - y) * stride; // bottom-up
            for (int x = 0; x < w; x++) {
                int argb;
                switch (bpp) {
                    case 32 -> {
                        int p = row + x * 4;
                        argb = ((d[p + 3] & 0xFF) << 24) | ((d[p + 2] & 0xFF) << 16) | ((d[p + 1] & 0xFF) << 8) | (d[p] & 0xFF);
                        anyAlpha |= (argb >>> 24) != 0;
                    }
                    case 24 -> {
                        int p = row + x * 3;
                        argb = 0xFF000000 | ((d[p + 2] & 0xFF) << 16) | ((d[p + 1] & 0xFF) << 8) | (d[p] & 0xFF);
                    }
                    default -> {
                        int bitIndex = x * bpp;
                        int v = ((d[row + bitIndex / 8] & 0xFF) >> (8 - bpp - (bitIndex % 8))) & ((1 << bpp) - 1);
                        if (v >= paletteSize) v = 0;
                        int p = paletteAt + v * 4;
                        argb = 0xFF000000 | ((d[p + 2] & 0xFF) << 16) | ((d[p + 1] & 0xFF) << 8) | (d[p] & 0xFF);
                    }
                }
                out[y * w + x] = argb;
            }
        }
        boolean useMask = maskAt >= 0 && (bpp != 32 || !anyAlpha);
        if (useMask) {
            for (int y = 0; y < h; y++) {
                int row = maskAt + (h - 1 - y) * maskStride;
                for (int x = 0; x < w; x++) {
                    boolean transparent = ((d[row + x / 8] >> (7 - x % 8)) & 1) != 0;
                    out[y * w + x] = transparent ? 0 : out[y * w + x] | 0xFF000000;
                }
            }
        }
        return new Image(w, h, out);
    }

    /** Area-average resample (premultiplied alpha) to {@code size}x{@code size}; upscaling repeats pixels. */
    private static int[] scale(Image src, int size) {
        int[] out = new int[size * size];
        for (int dy = 0; dy < size; dy++) {
            int y0 = dy * src.h / size, y1 = Math.max(y0 + 1, ((dy + 1) * src.h + size - 1) / size);
            for (int dx = 0; dx < size; dx++) {
                int x0 = dx * src.w / size, x1 = Math.max(x0 + 1, ((dx + 1) * src.w + size - 1) / size);
                long a = 0, r = 0, g = 0, bl = 0;
                int n = 0;
                for (int y = y0; y < Math.min(y1, src.h); y++) {
                    for (int x = x0; x < Math.min(x1, src.w); x++) {
                        int p = src.argb[y * src.w + x];
                        int pa = p >>> 24;
                        a += pa;
                        r += (long) ((p >> 16) & 0xFF) * pa;
                        g += (long) ((p >> 8) & 0xFF) * pa;
                        bl += (long) (p & 0xFF) * pa;
                        n++;
                    }
                }
                if (n == 0 || a == 0) continue;
                int oa = (int) (a / n);
                out[dy * size + dx] = (oa << 24) | ((int) (r / a) << 16) | ((int) (g / a) << 8) | (int) (bl / a);
            }
        }
        return out;
    }
}
