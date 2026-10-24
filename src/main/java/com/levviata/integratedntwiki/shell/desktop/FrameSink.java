package com.levviata.integratedntwiki.shell.desktop;

import java.awt.Rectangle;
import java.nio.ByteBuffer;

/** Receives the BGRA frames of a browser that is shown somewhere other than Minecraft's texture (the desktop window). JDK types only. */
public interface FrameSink {
    /** Called on the render thread from inside the CEF pump. {@code buffer} is only valid during the call. */
    void onFrame(ByteBuffer buffer, int width, int height, Rectangle[] dirtyRects);
}
