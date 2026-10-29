package com.levviata.integratedntwiki.compat;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.settings.KeyBinding;

/**
 * Facade with the 26.x {@code Minecraft} members the shared sources use ({@code gui.screen()}, {@code gui.setScreen},
 * {@code getWindow()}, {@code options}, {@code execute}, {@code getTextureManager}, {@code stop}), over 1.12.2's
 * {@link net.minecraft.client.Minecraft}. Screens that are not ours are handed out wrapped ({@link Screen.Foreign}) and
 * unwrapped again by {@link Gui#setScreen}.
 */
public final class Minecraft {
    private static final Minecraft INSTANCE = new Minecraft();

    public final Gui gui = new Gui();
    public final Options options = new Options();
    private final Window window = new Window();
    private TextureManager textures;

    private Minecraft() {}

    public static Minecraft getInstance() {
        return INSTANCE;
    }

    private static net.minecraft.client.Minecraft mc() {
        return net.minecraft.client.Minecraft.getMinecraft();
    }

    /** Whether a world is loaded (26.x: {@code mc.player != null}; the shared global-hotkey code asks this way, see the seam in staging.gradle). */
    public boolean hasPlayer() {
        return mc().player != null;
    }

    public Window getWindow() {
        return window;
    }

    /** Runs on the game thread (immediately when already there). */
    public void execute(Runnable task) {
        mc().addScheduledTask(task);
    }

    /** Whether the caller is the game thread (the threaded Chromium loop calls back on its own threads). */
    public boolean isSameThread() {
        return mc().isCallingFromMinecraftThread();
    }

    public synchronized TextureManager getTextureManager() {
        if (textures == null) textures = new TextureManager(mc().getTextureManager());
        return textures;
    }

    public Font font() {
        return new Font(mc().fontRenderer);
    }

    public void stop() {
        mc().shutdown();
    }

    public static final class Gui {
        private Gui() {}

        /** The current screen, or null in game. */
        public Screen screen() {
            return Screen.wrap(mc().currentScreen);
        }

        public void setScreen(Screen screen) {
            if (screen == null) mc().displayGuiScreen(null);
            else if (screen instanceof Screen.Foreign f) mc().displayGuiScreen(f.inner());
            else mc().displayGuiScreen(screen);
        }
    }

    /** The game window: one window, handle 1 (see {@link GLFW}). */
    public static final class Window {
        private Window() {}

        /**
         * Physical pixels per GUI unit. Derived from the open screen's own size ({@code displayWidth / width}), the same ratio
         * {@link Screen#handleMouseInput} uses to turn the pointer into GUI units, so the two always agree even when a GUI-scaling
         * mod (Scalar...) makes the scale something {@code ScaledResolution.getScaleFactor()} does not report.
         */
        public double getGuiScale() {
            net.minecraft.client.Minecraft m = mc();
            GuiScreen open = m.currentScreen;
            if (open != null && open.width > 0 && m.displayWidth > 0) return (double) m.displayWidth / open.width;
            return new ScaledResolution(m).getScaleFactor();
        }

        public void toggleFullScreen() {
            mc().toggleFullscreen();
        }

        public boolean isFullscreen() {
            return mc().isFullScreen();
        }

        public long getWindow() {
            return GLFW.glfwGetCurrentContext();
        }
    }

    public static final class Options {
        private Options() {}

        /** All key mappings the game has registered now. */
        public KeyMapping[] keyMappings() {
            KeyBinding[] all = mc().gameSettings.keyBindings;
            KeyMapping[] out = new KeyMapping[all.length];
            for (int i = 0; i < all.length; i++) out[i] = KeyMapping.of(all[i]);
            return out;
        }

        public Option fullscreen() {
            return new Option();
        }
    }

    /** The fullscreen option: {@code set} remembers the value in the game's options file. */
    public static final class Option {
        private Option() {}

        public void set(boolean value) {
            mc().gameSettings.fullScreen = value;
            mc().gameSettings.saveOptions();
        }
    }
}
