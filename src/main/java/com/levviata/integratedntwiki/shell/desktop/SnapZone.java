package com.levviata.integratedntwiki.shell.desktop;

/**
 * Where a shell can snap. Center is deliberately not a zone: it is the natural place a shell is put when it first reaches
 * the desktop ({@link Desktop#centered}), never something a drag falls into. Priority (ties at a corner) is declaration
 * order: LEFT, TOP, RIGHT, BOTTOM. New zones (corners, quarters ...) are added here and in {@link SnapEngine#target}.
 */
public enum SnapZone {
    NONE, LEFT, TOP, RIGHT, BOTTOM;

    public boolean snapped() { return this != NONE; }

    /** Releasing in this zone maximizes the window instead of giving it a part of the area. */
    public boolean maximizes() { return this == TOP; }
}
