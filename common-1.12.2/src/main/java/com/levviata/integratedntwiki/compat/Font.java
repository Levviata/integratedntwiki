package com.levviata.integratedntwiki.compat;

import net.minecraft.client.gui.FontRenderer;

/** Stand-in for the 26.x {@code Font}: the two measurements the shared screens use, over 1.12.2's {@link FontRenderer}. */
public final class Font {
    private final FontRenderer renderer;
    public final int lineHeight;

    public Font(FontRenderer renderer) {
        this.renderer = renderer;
        this.lineHeight = renderer.FONT_HEIGHT;
    }

    public FontRenderer renderer() {
        return renderer;
    }

    public int width(String text) {
        return renderer.getStringWidth(text);
    }

    public int width(Component text) {
        return renderer.getStringWidth(text.getString());
    }
}
