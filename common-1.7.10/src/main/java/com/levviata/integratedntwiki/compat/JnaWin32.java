package com.levviata.integratedntwiki.compat;

import com.sun.jna.Library;
import com.sun.jna.Native;

/**
 * {@link SystemCursors.Calls} through JNA, for the 1.7.10 target: a Java 8 game has no {@code java.lang.foreign}, and Minecraft 1.7.10 does
 * not ship JNA's core jar (only {@code jna-platform}, without the core classes), so this jar bundles JNA (see forge-1.7.10/build.gradle).
 * Loaded by name from {@code SystemCursors} only after the foreign-function route failed, so any other target simply never sees this class.
 * Handles and pointers are {@code long} (JNA maps it to a 64-bit integer; {@code SystemCursors} only runs on 64-bit Windows).
 */
public final class JnaWin32 implements SystemCursors.Calls {
    public interface User32Lib extends Library {
        long LoadCursorW(long hInstance, long name);
        int GetIconInfo(long hIcon, long info);
        long GetDC(long hwnd);
        int ReleaseDC(long hwnd, long hdc);
        int DrawIconEx(long hdc, int x, int y, long hIcon, int w, int h, int step, long brush, int flags);
        int GetSystemMetrics(int index);
    }

    public interface Gdi32Lib extends Library {
        long CreateCompatibleDC(long hdc);
        int DeleteDC(long hdc);
        long CreateDIBSection(long hdc, long bmi, int usage, long bitsOut, long section, int offset);
        long SelectObject(long hdc, long object);
        int DeleteObject(long object);
    }

    private final User32Lib user32 = Native.load("user32", User32Lib.class);
    private final Gdi32Lib gdi32 = Native.load("gdi32", Gdi32Lib.class);

    public JnaWin32() {}

    @Override public long loadCursor(long hInstance, long name) { return user32.LoadCursorW(hInstance, name); }
    @Override public int getIconInfo(long hIcon, long info) { return user32.GetIconInfo(hIcon, info); }
    @Override public long getDC(long hwnd) { return user32.GetDC(hwnd); }
    @Override public int releaseDC(long hwnd, long hdc) { return user32.ReleaseDC(hwnd, hdc); }
    @Override public long createCompatibleDC(long hdc) { return gdi32.CreateCompatibleDC(hdc); }
    @Override public int deleteDC(long hdc) { return gdi32.DeleteDC(hdc); }
    @Override public long createDIBSection(long hdc, long bmi, int usage, long bitsOut, long section, int offset) {
        return gdi32.CreateDIBSection(hdc, bmi, usage, bitsOut, section, offset);
    }
    @Override public long selectObject(long hdc, long object) { return gdi32.SelectObject(hdc, object); }
    @Override public int deleteObject(long object) { return gdi32.DeleteObject(object); }
    @Override public int drawIconEx(long hdc, int x, int y, long hIcon, int w, int h, int step, long brush, int flags) {
        return user32.DrawIconEx(hdc, x, y, hIcon, w, h, step, brush, flags);
    }
    @Override public int getSystemMetrics(int index) { return user32.GetSystemMetrics(index); }
}
