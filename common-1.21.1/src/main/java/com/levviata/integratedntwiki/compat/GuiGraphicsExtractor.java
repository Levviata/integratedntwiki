package com.levviata.integratedntwiki.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * 1.21.1 adapter with the 26.x {@code GuiGraphicsExtractor} method names the shared screens call, drawing through the
 * 1.21.1 {@link GuiGraphics}. Only the members the shared sources use exist here.
 */
public final class GuiGraphicsExtractor {
    private final GuiGraphics graphics;
    private final Pose pose;

    public GuiGraphicsExtractor(GuiGraphics graphics) {
        this.graphics = graphics;
        this.pose = new Pose(graphics.pose());
    }

    /** The vanilla object behind this adapter (for rendering a parent screen or widgets). */
    public GuiGraphics graphics() {
        return graphics;
    }

    /** 26.x draws in layers; before it the later draw call is simply on top. */
    public void nextStratum() {
    }

    public void fill(int x1, int y1, int x2, int y2, int color) {
        graphics.fill(x1, y1, x2, y2, color);
    }

    public void text(Font font, String text, int x, int y, int color, boolean shadow) {
        graphics.drawString(font, text, x, y, color, shadow);
    }

    public void text(Font font, Component text, int x, int y, int color, boolean shadow) {
        graphics.drawString(font, text, x, y, color, shadow);
    }

    public void centeredText(Font font, Component text, int x, int y, int color) {
        graphics.drawCenteredString(font, text, x, y, color);
    }

    public void enableScissor(int x1, int y1, int x2, int y2) {
        graphics.enableScissor(x1, y1, x2, y2);
    }

    public void disableScissor() {
        graphics.disableScissor();
    }

    /** 26.x: {@code blit(pipeline, texture, x, y, u, v, width, height, textureWidth, textureHeight)}. */
    public void blit(RenderPipelines.Pipeline pipeline, net.minecraft.resources.ResourceLocation texture, int x, int y, float u, float v,
                     int width, int height, int textureWidth, int textureHeight) {
        graphics.blit(texture, x, y, u, v, width, height, textureWidth, textureHeight);
    }

    public Pose pose() {
        return pose;
    }

    /** The 2D matrix-stack calls of 26.x ({@code pushMatrix / scale(x, y) / popMatrix}) on 1.21.1's {@link PoseStack}. */
    public static final class Pose {
        private final PoseStack stack;

        private Pose(PoseStack stack) {
            this.stack = stack;
        }

        public void pushMatrix() {
            stack.pushPose();
        }

        public void scale(float x, float y) {
            stack.scale(x, y, 1F);
        }

        public void popMatrix() {
            stack.popPose();
        }
    }
}
