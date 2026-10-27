package com.levviata.integratedntwiki.compat;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.nio.IntBuffer;
import java.util.Optional;

/**
 * The cursors the user's operating system is actually showing (their theme, a custom pointer pack, the accessibility size), as pixels, so
 * the game window can show the same ones when Chromium asks for a hand, an I-beam or a resize arrow. LWJGL 2 cannot ask the OS for its
 * shapes, only accept an image.
 *
 * <p>Windows (64-bit) only: {@code LoadCursorW} gives the current scheme's cursor for a standard id, {@code GetIconInfo} its hotspot, and
 * {@code DrawIconEx} onto a 32-bit bitmap renders it. It is rendered twice, on black and on white, and the alpha channel and colour are
 * recovered from the two, which is exact for alpha cursors and for the classic one-bit-mask ones; a classic "invert" pixel (text cursors in
 * the old schemes) has no fixed colour and is drawn opaque white. An animated cursor gives its first frame.
 *
 * <p>No JNA or LWJGL needed and nothing the legacy targets lack: the user32 / gdi32 calls go through reflection on {@code java.lang.foreign}
 * (absent on Java 8 / 17: then {@link #pixels} answers null and the caller draws its own shape), and native memory is read and written with
 * {@code sun.misc.Unsafe}. Every failure is a null answer, never an exception.
 */
final class SystemCursors {
    private SystemCursors() {}

    /** An ARGB image, top-down, and the hotspot measured from its top-left corner. */
    static final class Image {
        final int width, height, hotX, hotY;
        final int[] argb;
        Image(int width, int height, int[] argb, int hotX, int hotY) { this.width = width; this.height = height; this.argb = argb; this.hotX = hotX; this.hotY = hotY; }
        int width() { return width; }
        int height() { return height; }
        int[] argb() { return argb; }
        int hotX() { return hotX; }
        int hotY() { return hotY; }
    }

    private static final int DIB_RGB_COLORS = 0, DI_NORMAL = 3, SM_CXCURSOR = 13, SM_CYCURSOR = 14;

    /**
     * The nine user32 / gdi32 calls, with pointers and handles as {@code long} (64-bit Windows). Two implementations: {@code java.lang.foreign}
     * by reflection (below, Java 22+), and JNA ({@code JnaWin32}, only in the 1.7.10 jar, which bundles JNA because a Java 8 game has neither).
     */
    interface Calls {
        long loadCursor(long hInstance, long name) throws Throwable;
        int getIconInfo(long hIcon, long info) throws Throwable;
        long getDC(long hwnd) throws Throwable;
        int releaseDC(long hwnd, long hdc) throws Throwable;
        long createCompatibleDC(long hdc) throws Throwable;
        int deleteDC(long hdc) throws Throwable;
        long createDIBSection(long hdc, long bmi, int usage, long bitsOut, long section, int offset) throws Throwable;
        long selectObject(long hdc, long object) throws Throwable;
        int deleteObject(long object) throws Throwable;
        int drawIconEx(long hdc, int x, int y, long hIcon, int w, int h, int step, long brush, int flags) throws Throwable;
        int getSystemMetrics(int index) throws Throwable;
    }

    private static boolean tried, ok;
    private static String reason = "not tried";
    private static sun.misc.Unsafe unsafe;
    private static Calls calls;

    /** Why {@link #pixels} answers null, for the log: empty while it works. */
    static synchronized String reason() { return ok ? lastError : reason; }
    private static String lastError = "";

    /** The Windows IDC_* id for a GLFW standard cursor shape, or 0 when there is none (the arrow is the window's own default). */
    static int idcFor(int glfwShape) {
        switch (glfwShape) {
            case 0x36002: return 32513; // I-beam
            case 0x36003: return 32515; // crosshair
            case 0x36004: return 32649; // hand
            case 0x36005: return 32644; // size west-east
            case 0x36006: return 32645; // size north-south
            case 0x36007: return 32642; // size northwest-southeast
            case 0x36008: return 32643; // size northeast-southwest
            case 0x36009: return 32646; // size all
            case 0x3600A: return 32648; // not allowed
            case 0x7F001: return 32514; // wait
            case 0x7F002: return 32650; // working in background (progress)
            case 0x7F003: return 32651; // help
            default: return 0;
        }
    }

    /** The user's current cursor for the GLFW standard shape, or null when this system cannot say (the caller falls back to a drawn one). */
    static synchronized Image pixels(int glfwShape) { return pixels(glfwShape, true); }

    /** As {@link #pixels(int)}; {@code invertWhite} says what colour the classic "invert" pixels (the text cursor) get: white or black. */
    static synchronized Image pixels(int glfwShape, boolean invertWhite) {
        int idc = idcFor(glfwShape);
        if (idc == 0 || !supported()) return null;
        try {
            return render(idc, invertWhite);
        } catch (Throwable t) {
            lastError = "rendering the cursor failed: " + t;
            return null;
        }
    }

    private static boolean supported() {
        if (!tried) {
            tried = true;
            try {
                if (!System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win") || !System.getProperty("os.arch", "").contains("64")) {
                    reason = "not 64-bit Windows";
                } else {
                    Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
                    f.setAccessible(true);
                    unsafe = (sun.misc.Unsafe) f.get(null);
                    String why = "";
                    try {
                        calls = new Foreign();
                    } catch (Throwable t) {
                        why = "no java.lang.foreign (" + t + ")";
                    }
                    if (calls == null) {
                        try {
                            calls = (Calls) Class.forName("com.levviata.integratedntwiki.compat.JnaWin32").getDeclaredConstructor().newInstance();
                        } catch (Throwable t) {
                            reason = why + "; no JNA either (" + t + ")";
                        }
                    }
                    ok = calls != null;
                }
            } catch (Throwable t) {
                reason = t.toString();
            }
        }
        return ok;
    }

    private static Image render(int idc, boolean invertWhite) throws Throwable {
        long hCursor = calls.loadCursor(0L, (long) idc);
        if (hCursor == 0L) return null;
        int w = calls.getSystemMetrics(SM_CXCURSOR), h = calls.getSystemMetrics(SM_CYCURSOR);
        if (w <= 0 || h <= 0 || w > 256 || h > 256) w = h = 32;
        long info = unsafe.allocateMemory(32), bmi = unsafe.allocateMemory(48), bitsOut = unsafe.allocateMemory(8);
        long screen = 0L, memDc = 0L, dib = 0L, maskBmp = 0L, colorBmp = 0L;
        try {
            unsafe.setMemory(info, 32, (byte) 0);
            if (calls.getIconInfo(hCursor, info) == 0) return null;
            int hotX = unsafe.getInt(info + 4), hotY = unsafe.getInt(info + 8); // ICONINFO (x64): fIcon 0, xHotspot 4, yHotspot 8, hbmMask 16, hbmColor 24
            maskBmp = unsafe.getLong(info + 16);
            colorBmp = unsafe.getLong(info + 24);
            unsafe.setMemory(bmi, 48, (byte) 0); // BITMAPINFOHEADER: top-down (negative height), 32 bits per pixel, uncompressed
            unsafe.putInt(bmi, 40);
            unsafe.putInt(bmi + 4, w);
            unsafe.putInt(bmi + 8, -h);
            unsafe.putShort(bmi + 12, (short) 1);
            unsafe.putShort(bmi + 14, (short) 32);
            screen = calls.getDC(0L);
            memDc = calls.createCompatibleDC(screen);
            unsafe.putLong(bitsOut, 0L);
            dib = calls.createDIBSection(memDc, bmi, DIB_RGB_COLORS, bitsOut, 0L, 0);
            long bits = unsafe.getLong(bitsOut);
            if (memDc == 0L || dib == 0L || bits == 0L) return null;
            calls.selectObject(memDc, dib);
            int n = w * h;
            int[] onBlack = new int[n], onWhite = new int[n];
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < n; i++) unsafe.putInt(bits + 4L * i, pass == 0 ? 0 : 0x00FFFFFF);
                if (calls.drawIconEx(memDc, 0, 0, hCursor, w, h, 0, 0L, DI_NORMAL) == 0) return null;
                int[] target = pass == 0 ? onBlack : onWhite;
                for (int i = 0; i < n; i++) target[i] = unsafe.getInt(bits + 4L * i);
            }
            int[] argb = new int[n];
            for (int i = 0; i < n; i++) argb[i] = combine(onBlack[i], onWhite[i], invertWhite);
            return new Image(w, h, argb, Math.max(0, Math.min(w - 1, hotX)), Math.max(0, Math.min(h - 1, hotY)));
        } finally {
            if (dib != 0L) calls.deleteObject(dib);
            if (memDc != 0L) calls.deleteDC(memDc);
            if (screen != 0L) calls.releaseDC(0L, screen);
            if (maskBmp != 0L) calls.deleteObject(maskBmp); // GetIconInfo hands out copies the caller must free
            if (colorBmp != 0L) calls.deleteObject(colorBmp);
            unsafe.freeMemory(info);
            unsafe.freeMemory(bmi);
            unsafe.freeMemory(bitsOut);
        }
    }

    /** One pixel from its rendering on black and on white (0xAARRGGBB with the top byte unused). Pure: see {@code combine} in the self-test. */
    static int combine(int onBlack, int onWhite, boolean invertWhite) {
        int br = (onBlack >> 16) & 0xFF, bg = (onBlack >> 8) & 0xFF, bb = onBlack & 0xFF;
        int wr = (onWhite >> 16) & 0xFF, wg = (onWhite >> 8) & 0xFF, wb = onWhite & 0xFF;
        int diff = ((wr - br) + (wg - bg) + (wb - bb)) / 3; // 255 where nothing was drawn, 0 where the pixel is opaque
        if (diff < 0) return invertWhite ? 0xFFFFFFFF : 0xFF000000; // an invert pixel (the classic text cursor): white on black, black on white; shown white, which also reads on dark pages
        int alpha = 255 - Math.min(255, diff);
        if (alpha == 0) return 0;
        int r = Math.min(255, br * 255 / alpha), g = Math.min(255, bg * 255 / alpha), b = Math.min(255, bb * 255 / alpha);
        return (alpha << 24) | (r << 16) | (g << 8) | b;
    }

    /** The pixels as the IntBuffer LWJGL 2 wants for a cursor: bottom-up ARGB. */
    static IntBuffer bottomUp(Image image, IntBuffer into) {
        for (int y = image.height() - 1; y >= 0; y--) for (int x = 0; x < image.width(); x++) into.put(image.argb()[y * image.width() + x]);
        into.flip();
        return into;
    }

    /** The calls through {@code java.lang.foreign}, by reflection (no foreign symbol in the bytecode: Java 8 / 17 just fail to build it). */
    private static final class Foreign implements Calls {
        private final MethodHandle loadCursor, getIconInfo, getDC, releaseDC, createCompatibleDC, deleteDC, createDIBSection, selectObject, deleteObject,
                drawIconEx, getSystemMetrics;

        Foreign() throws Throwable {
            Class<?> linkerC = Class.forName("java.lang.foreign.Linker");
            Class<?> arenaC = Class.forName("java.lang.foreign.Arena");
            Class<?> lookupC = Class.forName("java.lang.foreign.SymbolLookup");
            Class<?> layoutC = Class.forName("java.lang.foreign.MemoryLayout");
            Class<?> valueC = Class.forName("java.lang.foreign.ValueLayout");
            Class<?> descC = Class.forName("java.lang.foreign.FunctionDescriptor");
            Class<?> segC = Class.forName("java.lang.foreign.MemorySegment");
            Class<?> optC = Class.forName("java.lang.foreign.Linker$Option");
            Object linker = linkerC.getMethod("nativeLinker").invoke(null);
            Object global = arenaC.getMethod("global").invoke(null);
            Object user32 = lookupC.getMethod("libraryLookup", String.class, arenaC).invoke(null, "user32", global);
            Object gdi32 = lookupC.getMethod("libraryLookup", String.class, arenaC).invoke(null, "gdi32", global);
            Object I = valueC.getField("JAVA_INT").get(null), J = valueC.getField("JAVA_LONG").get(null);
            Object none = Array.newInstance(optC, 0);
            // pointers and handles are passed as long (64-bit Windows), so no foreign memory types are needed
            loadCursor = handle(linkerC, lookupC, layoutC, descC, segC, none, linker, user32, "LoadCursorW", J, J, J);
            getIconInfo = handle(linkerC, lookupC, layoutC, descC, segC, none, linker, user32, "GetIconInfo", I, J, J);
            getDC = handle(linkerC, lookupC, layoutC, descC, segC, none, linker, user32, "GetDC", J, J);
            releaseDC = handle(linkerC, lookupC, layoutC, descC, segC, none, linker, user32, "ReleaseDC", I, J, J);
            drawIconEx = handle(linkerC, lookupC, layoutC, descC, segC, none, linker, user32, "DrawIconEx", I, J, I, I, J, I, I, J, I);
            getSystemMetrics = handle(linkerC, lookupC, layoutC, descC, segC, none, linker, user32, "GetSystemMetrics", I, I);
            createCompatibleDC = handle(linkerC, lookupC, layoutC, descC, segC, none, linker, gdi32, "CreateCompatibleDC", J, J);
            deleteDC = handle(linkerC, lookupC, layoutC, descC, segC, none, linker, gdi32, "DeleteDC", I, J);
            createDIBSection = handle(linkerC, lookupC, layoutC, descC, segC, none, linker, gdi32, "CreateDIBSection", J, J, J, I, J, J, I);
            selectObject = handle(linkerC, lookupC, layoutC, descC, segC, none, linker, gdi32, "SelectObject", J, J, J);
            deleteObject = handle(linkerC, lookupC, layoutC, descC, segC, none, linker, gdi32, "DeleteObject", I, J);
        }

        @Override public long loadCursor(long hInstance, long name) throws Throwable { return (long) loadCursor.invoke(hInstance, name); }
        @Override public int getIconInfo(long hIcon, long info) throws Throwable { return (int) getIconInfo.invoke(hIcon, info); }
        @Override public long getDC(long hwnd) throws Throwable { return (long) getDC.invoke(hwnd); }
        @Override public int releaseDC(long hwnd, long hdc) throws Throwable { return (int) releaseDC.invoke(hwnd, hdc); }
        @Override public long createCompatibleDC(long hdc) throws Throwable { return (long) createCompatibleDC.invoke(hdc); }
        @Override public int deleteDC(long hdc) throws Throwable { return (int) deleteDC.invoke(hdc); }
        @Override public long createDIBSection(long hdc, long bmi, int usage, long bitsOut, long section, int offset) throws Throwable {
            return (long) createDIBSection.invoke(hdc, bmi, usage, bitsOut, section, offset);
        }
        @Override public long selectObject(long hdc, long object) throws Throwable { return (long) selectObject.invoke(hdc, object); }
        @Override public int deleteObject(long object) throws Throwable { return (int) deleteObject.invoke(object); }
        @Override public int drawIconEx(long hdc, int x, int y, long hIcon, int w, int h, int step, long brush, int flags) throws Throwable {
            return (int) drawIconEx.invoke(hdc, x, y, hIcon, w, h, step, brush, flags);
        }
        @Override public int getSystemMetrics(int index) throws Throwable { return (int) getSystemMetrics.invoke(index); }

        /** A downcall handle for {@code name} in {@code library}; {@code layouts[0]} is the return layout, the rest the parameters. */
        private static MethodHandle handle(Class<?> linkerC, Class<?> lookupC, Class<?> layoutC, Class<?> descC, Class<?> segC, Object none, Object linker,
                                           Object library, String name, Object... layouts) throws Throwable {
            Object symbol = ((Optional<?>) lookupC.getMethod("find", String.class).invoke(library, name)).orElseThrow();
            Object params = Array.newInstance(layoutC, layouts.length - 1);
            for (int i = 1; i < layouts.length; i++) Array.set(params, i - 1, layouts[i]);
            Object descriptor = descC.getMethod("of", layoutC, params.getClass()).invoke(null, layouts[0], params);
            return (MethodHandle) linkerC.getMethod("downcallHandle", segC, descC, none.getClass()).invoke(linker, symbol, descriptor, none);
        }
    }
}
