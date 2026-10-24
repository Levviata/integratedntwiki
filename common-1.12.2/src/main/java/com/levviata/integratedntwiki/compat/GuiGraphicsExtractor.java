package com.levviata.integratedntwiki.compat;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

/**
 * 1.12.2 adapter with the 26.x {@code GuiGraphicsExtractor} method names the shared screens call, drawing with the
 * fixed-function GUI helpers ({@link Gui}, {@link GlStateManager}). Only the members the shared sources use exist here.
 * Scissor rectangles nest (the inner one is intersected with the outer), as in 26.x.
 */
public final class GuiGraphicsExtractor {
    private final Pose pose = new Pose();
    private final Deque<int[]> scissors = new ArrayDeque<>();

    public void fill(int x1, int y1, int x2, int y2, int color) {
        Gui.drawRect(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2), color);
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    public void text(Font font, String text, int x, int y, int color, boolean shadow) {
        font.renderer().drawString(text, (float) x, (float) y, color, shadow);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    public void text(Font font, Component text, int x, int y, int color, boolean shadow) {
        text(font, text.getString(), x, y, color, shadow);
    }

    public void centeredText(Font font, Component text, int x, int y, int color) {
        String s = text.getString();
        font.renderer().drawStringWithShadow(s, (float) (x - font.width(s) / 2), (float) y, color);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    public void enableScissor(int x1, int y1, int x2, int y2) {
        int[] rect = {x1, y1, x2, y2};
        int[] outer = scissors.peek();
        if (outer != null) {
            rect[0] = Math.max(rect[0], outer[0]);
            rect[1] = Math.max(rect[1], outer[1]);
            rect[2] = Math.min(rect[2], outer[2]);
            rect[3] = Math.min(rect[3], outer[3]);
        }
        scissors.push(rect);
        apply(rect);
    }

    public void disableScissor() {
        scissors.poll();
        int[] outer = scissors.peek();
        if (outer == null) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        else apply(outer);
    }

    private static void apply(int[] r) {
        Minecraft mc = Minecraft.getMinecraft();
        int scale = new ScaledResolution(mc).getScaleFactor();
        int w = Math.max(0, r[2] - r[0]), h = Math.max(0, r[3] - r[1]);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(r[0] * scale, mc.displayHeight - r[3] * scale, w * scale, h * scale);
    }

    /** 26.x: {@code blit(pipeline, texture, x, y, u, v, width, height, textureWidth, textureHeight)}. */
    public void blit(RenderPipelines.Pipeline pipeline, Identifier texture, int x, int y, float u, float v,
                     int width, int height, int textureWidth, int textureHeight) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
        Gui.drawModalRectWithCustomSizedTexture(x, y, u, v, width, height, (float) textureWidth, (float) textureHeight);
    }

    public Pose pose() {
        return pose;
    }

    /** The 2D matrix-stack calls of 26.x ({@code pushMatrix / scale(x, y) / popMatrix}) on the GL matrix stack. */
    public static final class Pose {
        private Pose() {}

        public void pushMatrix() {
            GlStateManager.pushMatrix();
        }

        public void scale(float x, float y) {
            GlStateManager.scale(x, y, 1F);
        }

        public void popMatrix() {
            GlStateManager.popMatrix();
        }
    }
}
