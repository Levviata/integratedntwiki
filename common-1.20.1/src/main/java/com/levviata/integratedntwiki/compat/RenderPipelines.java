package com.levviata.integratedntwiki.compat;

/** 1.20.1 stand-in for 26.x {@code RenderPipelines}: 1.20.1 has one fixed GUI texture path, so this is only a marker. */
public final class RenderPipelines {
    public static final class Pipeline {
        private Pipeline() {}
    }

    /** The textured-quad GUI pipeline; {@link GuiGraphicsExtractor#blit} draws with vanilla's position-texture shader. */
    public static final Pipeline GUI_TEXTURED = new Pipeline();

    private RenderPipelines() {}
}
