package com.levviata.integratedntwiki.compat;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Stand-in for LWJGL 3's {@code MemoryStack} (1.7.10 ships LWJGL 2): {@code stackPush()} / {@code malloc(n)} over direct byte buffers. */
public final class MemoryStack implements AutoCloseable {
    private MemoryStack() {}

    public static MemoryStack stackPush() {
        return new MemoryStack();
    }

    public ByteBuffer malloc(int size) {
        return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
    }

    @Override
    public void close() {}
}
