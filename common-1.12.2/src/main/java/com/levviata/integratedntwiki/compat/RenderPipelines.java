package com.levviata.integratedntwiki.compat;

/** Stand-in for 26.x {@code RenderPipelines}: 1.12.2 draws with the fixed-function pipeline, so this is only a marker. */
public final class RenderPipelines {
    public static final class Pipeline {
        private Pipeline() {}
    }

    public static final Pipeline GUI_TEXTURED = new Pipeline();

    private RenderPipelines() {}
}
