package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.WikiLog;
import com.levviata.integratedntwiki.shell.PadIdentity;
import com.levviata.integratedntwiki.shell.PadRawSdl;
import com.levviata.integratedntwiki.shell.PadSnapshot;
import java.lang.reflect.Method;
import java.nio.IntBuffer;

/**
 * Phase 7 (Cleanroom 1.12.2 and, with lwjgl3ify, Forge 1.7.10 version of the NeoForge 26.2 class of the same name; the class keeps its name
 * so {@link PadRuntime} is shared, but it reads SDL 3, not GLFW; the one source is staged by both targets): Cleanroom 0.7.0 replaced GLFW with SDL 3 entirely, so a controller is read through LWJGL's
 * SDL 3 gamepad binding ({@code org.lwjgl.sdl.SDLGamepad}). SDL already normalises every pad it has a mapping for to one layout, so
 * {@link PadRawSdl} turns it into the same {@link PadSnapshot} as the GLFW path, and {@link PadIdentity#identifySdl} names the family
 * from SDL's gamepad type and the USB ids.
 * <p>
 * Everything SDL is reached by reflection: if the runtime has no {@code org.lwjgl.sdl} (or it differs), the source reports
 * "unavailable" and the controller layer is simply inert, rather than failing to load the mod. The signatures used were read from the
 * LWJGL 3 javadoc ({@code SDL_GetGamepads() -> IntBuffer}, {@code SDL_OpenGamepad(int) -> long}, {@code SDL_GetGamepadButton(long,int)},
 * {@code SDL_GetGamepadAxis(long,int) -> short}, {@code SDL_GetGamepadType/Vendor/Product/Name(long)}, {@code SDL_GamepadConnected(long)},
 * {@code SDL_UpdateGamepads()}, {@code SDL_CloseGamepad(long)}, {@code SDL_InitSubSystem(int)}). The mapping database is SDL's own
 * (set {@code SDL_GAMECONTROLLERCONFIG} for extra mappings); this class does not load a database file.
 * <p>
 * Not exercised by any automated test: it needs a device and an SDL 3 runtime, and no test in this repository has either.
 */
final class GlfwPadSource {
    private static final int INIT_GAMEPAD_FALLBACK = 0x00002000; // SDL_INIT_GAMEPAD in SDL 3 (the constant is read from SDLInit when present)
    private static final long RESCAN_MS = 1000;

    private boolean resolved;
    private boolean available;
    private String status = "no controller connected";
    private Method getGamepads, openGamepad, getButton, getAxis, getType, getVendor, getProduct, getName, connected, update, close, free;
    private long pad;
    private PadIdentity.Result identity;
    private String name = "";
    private long lastScan;

    PadIdentity.Result identity() { return identity; }
    String status() { return status; }
    String deviceName() { return name; }
    boolean connected() { return pad != 0; }

    /** @return the pad's current state, or null when no usable controller is connected */
    PadSnapshot poll(boolean swapNintendoFace) {
        if (!resolved) resolve();
        if (!available) return null;
        try {
            update.invoke(null);
            if (pad != 0 && !((Boolean) connected.invoke(null, pad))) {
                WikiLog.info("Controller {} disconnected", name);
                close.invoke(null, pad);
                pad = 0;
                identity = null;
            }
            if (pad == 0) {
                long now = System.currentTimeMillis();
                if (now - lastScan < RESCAN_MS) return null;
                lastScan = now;
                if (!open()) return null;
            }
            boolean[] buttons = new boolean[PadRawSdl.BUTTON_COUNT];
            for (int i = 0; i < buttons.length; i++) buttons[i] = (Boolean) getButton.invoke(null, pad, i);
            short[] axes = new short[PadRawSdl.AXIS_COUNT];
            for (int i = 0; i < axes.length; i++) axes[i] = (Short) getAxis.invoke(null, pad, i);
            return PadRawSdl.snapshot(identity.profile(), buttons, axes, swapNintendoFace);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            available = false;
            pad = 0;
            identity = null;
            status = "the SDL 3 gamepad API failed: " + e;
            WikiLog.warn("Controller support through SDL 3 stopped: {}", e.toString());
            return null;
        }
    }

    private boolean open() throws ReflectiveOperationException {
        // the returned array is native memory the caller must SDL_free (Cleanroom's own Gamepads does `SDLStdinc.SDL_free(ids.rewind())`)
        IntBuffer ids = (IntBuffer) getGamepads.invoke(null);
        if (ids == null || !ids.hasRemaining()) {
            release(ids);
            status = "no controller connected";
            return false;
        }
        int instance = ids.get(ids.position());
        release(ids);
        long handle = (Long) openGamepad.invoke(null, instance);
        if (handle == 0) {
            status = "a controller is connected but SDL could not open it";
            return false;
        }
        pad = handle;
        String n = (String) getName.invoke(null, pad);
        name = n == null ? "" : n;
        int type = (Integer) getType.invoke(null, pad);
        int vendor = ((Short) getVendor.invoke(null, pad)) & 0xFFFF;
        int product = ((Short) getProduct.invoke(null, pad)) & 0xFFFF;
        identity = PadIdentity.identifySdl(type, vendor, product, name);
        status = identity.describe();
        WikiLog.info("Controller connected: '{}' -> {}", name, identity.describe());
        return true;
    }

    /** True on Minecraft 1.7.10 (Forge's old package), where SDL 3 exists only when lwjgl3ify runs the game on LWJGL 3. */
    private static boolean legacyForge() {
        try {
            Class.forName("cpw.mods.fml.common.Loader", false, GlfwPadSource.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private void release(IntBuffer ids) throws ReflectiveOperationException {
        if (ids != null && free != null) free.invoke(null, ids.rewind());
    }

    private void resolve() {
        resolved = true;
        try {
            ClassLoader cl = GlfwPadSource.class.getClassLoader();
            Class<?> init = Class.forName("org.lwjgl.sdl.SDLInit", true, cl);
            Class<?> gp = Class.forName("org.lwjgl.sdl.SDLGamepad", true, cl);
            int flag = INIT_GAMEPAD_FALLBACK;
            try { flag = init.getField("SDL_INIT_GAMEPAD").getInt(null); } catch (ReflectiveOperationException ignored) { /* keep the SDL 3 value */ }
            if (!(Boolean) init.getMethod("SDL_InitSubSystem", int.class).invoke(null, flag)) {
                status = "SDL 3 is present but its gamepad subsystem could not start";
                return;
            }
            getGamepads = gp.getMethod("SDL_GetGamepads");
            openGamepad = gp.getMethod("SDL_OpenGamepad", int.class);
            getButton = gp.getMethod("SDL_GetGamepadButton", long.class, int.class);
            getAxis = gp.getMethod("SDL_GetGamepadAxis", long.class, int.class);
            getType = gp.getMethod("SDL_GetGamepadType", long.class);
            getVendor = gp.getMethod("SDL_GetGamepadVendor", long.class);
            getProduct = gp.getMethod("SDL_GetGamepadProduct", long.class);
            getName = gp.getMethod("SDL_GetGamepadName", long.class);
            connected = gp.getMethod("SDL_GamepadConnected", long.class);
            update = gp.getMethod("SDL_UpdateGamepads");
            close = gp.getMethod("SDL_CloseGamepad", long.class);
            try { // optional: without it the few bytes of the id array are left to SDL
                free = Class.forName("org.lwjgl.sdl.SDLStdinc", true, cl).getMethod("SDL_free", IntBuffer.class);
            } catch (ReflectiveOperationException ignored) { free = null; }
            available = true;
            WikiLog.info("Controller input: reading gamepads through SDL 3");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // Minecraft 1.7.10 has SDL 3 only when the lwjgl3ify mod runs the game on LWJGL 3
            status = legacyForge() ? "lwjgl3ify isn't present! Controller support is skipped..."
                    : "no SDL 3 gamepad API in this runtime (" + e.getClass().getSimpleName() + "): controllers are not read";
            if (legacyForge()) WikiLog.warn("Controller input unavailable: {} ({})", status, e.toString());
            else WikiLog.info("Controller input unavailable: {} ({})", status, e.toString());
        }
    }
}
