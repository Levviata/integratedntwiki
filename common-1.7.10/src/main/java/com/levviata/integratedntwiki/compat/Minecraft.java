package com.levviata.integratedntwiki.compat;

import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.opengl.Display;

/**
 * Facade with the 26.x {@code Minecraft} members the shared sources use ({@code gui.screen()}, {@code gui.setScreen},
 * {@code getWindow()}, {@code options}, {@code execute}, {@code getTextureManager}, {@code stop}), over 1.7.10's
 * {@link net.minecraft.client.Minecraft}. Screens that are not ours are handed out wrapped ({@link Screen.Foreign}) and unwrapped
 * again by {@link Gui#setScreen}. 1.7.10 has no scheduled-task queue: {@link #execute} queues, {@link #drain} (called every client tick
 * and frame by the loader layer) runs the tasks on the game thread.
 */
public final class Minecraft {
    private static final Minecraft INSTANCE = new Minecraft();
    private static final ConcurrentLinkedQueue<Runnable> TASKS = new ConcurrentLinkedQueue<>();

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
        return mc().thePlayer != null;
    }

    public Window getWindow() {
        return window;
    }

    /** Runs on the game thread, at the next {@link #drain}. */
    public void execute(Runnable task) {
        TASKS.add(task);
    }

    /** The game thread, learned from the first {@link #drain} (called every client tick); 1.7.10 has no {@code isSameThread}. */
    private static volatile Thread gameThread;

    /** Whether the caller is the game thread (the threaded Chromium loop calls back on its own threads). */
    public boolean isSameThread() {
        Thread known = gameThread;
        Thread current = Thread.currentThread();
        if (known != null) return current == known;
        String name = current.getName(); // before the first tick: the game thread is "Client thread" or "main"
        return name.equals("Client thread") || name.equals("main");
    }

    /** Runs the queued tasks (game thread). */
    public static void drain() {
        if (gameThread == null) gameThread = Thread.currentThread();
        for (Runnable r; (r = TASKS.poll()) != null; ) {
            try {
                r.run();
            } catch (RuntimeException e) {
                com.levviata.integratedntwiki.IntegratedNTWiki.LOGGER.error("A queued game-thread task failed", e);
            }
        }
    }

    public synchronized TextureManager getTextureManager() {
        if (textures == null) textures = new TextureManager(mc().renderEngine);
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

        public double getGuiScale() {
            net.minecraft.client.Minecraft mc = mc();
            return new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        }

        public void toggleFullScreen() {
            mc().toggleFullscreen();
        }

        public boolean isFullscreen() {
            return Display.isFullscreen();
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
