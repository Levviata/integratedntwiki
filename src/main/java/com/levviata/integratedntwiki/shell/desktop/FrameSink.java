package com.levviata.integratedntwiki.shell.desktop;

import java.awt.Rectangle;
import java.nio.ByteBuffer;

/** Receives the BGRA frames of a browser that is shown somewhere other than Minecraft's texture (the desktop window). JDK types only. */
public interface FrameSink {
    /** Called on the render thread from inside the CEF pump. {@code buffer} is only valid during the call. */
    void onFrame(ByteBuffer buffer, int width, int height, Rectangle[] dirtyRects);

    /**
     * The page asked for a pointer shape (Chromium's cursor type name, e.g. {@code HAND}, {@code IBEAM}). Called on the render thread.
     * The sink shows it on its own window: the game window's cursor must not be touched while the browser is somewhere else.
     */
    default void onCursor(String cefCursorName) {}
}
