package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.WikiLog;
import com.levviata.integratedntwiki.shell.PadIdentity;
import com.levviata.integratedntwiki.shell.PadRawGamepad;
import com.levviata.integratedntwiki.shell.PadSnapshot;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryStack;

/**
 * Phase 7: reads a real controller through GLFW's gamepad API and turns it into {@link PadSnapshot}s. This is the only place the
 * mod touches the hardware. GLFW normalises every controller it has a mapping for to one layout (positions, not labels), so a
 * DualSense, an Xbox pad and a Switch 2 pad all arrive as the same slots; {@link PadIdentity} then says which printed names apply.
 * A device GLFW has no gamepad mapping for is reported as present but unusable (see {@link #status()}); an optional
 * {@code config/integratedntwiki/gamecontrollerdb.txt} in SDL's mapping format is loaded once to teach GLFW more devices.
 * <p>
 * Not exercised by any automated test: it needs a device, and no test in this repository has one.
 */
final class GlfwPadSource {
    private int jid = -1;
    private PadIdentity.Result identity;
    private String status = "no controller connected";
    private String name = "";
    private boolean mappingsLoaded;

    PadIdentity.Result identity() { return identity; }
    String status() { return status; }
    String deviceName() { return name; }
    boolean connected() { return jid >= 0; }

    /** @return the pad's current state, or null when no usable controller is connected */
    PadSnapshot poll(boolean swapNintendoFace) {
        loadMappings();
        if (jid >= 0 && !(GLFW.glfwJoystickPresent(jid) && GLFW.glfwJoystickIsGamepad(jid))) {
            WikiLog.info("Controller {} disconnected", name);
            jid = -1;
            identity = null;
        }
        if (jid < 0) {
            int unmapped = -1;
            for (int i = GLFW.GLFW_JOYSTICK_1; i <= GLFW.GLFW_JOYSTICK_LAST; i++) {
                if (!GLFW.glfwJoystickPresent(i)) continue;
                if (GLFW.glfwJoystickIsGamepad(i)) { jid = i; break; }
                if (unmapped < 0) unmapped = i;
            }
            if (jid < 0) {
                status = unmapped < 0 ? "no controller connected"
                        : "a device is connected but GLFW has no gamepad mapping for it: " + GLFW.glfwGetJoystickName(unmapped);
                return null;
            }
            name = String.valueOf(GLFW.glfwGetGamepadName(jid));
            identity = PadIdentity.identify(name, GLFW.glfwGetJoystickGUID(jid));
            status = identity.describe();
            WikiLog.info("Controller connected: '{}' -> {}", name, identity.describe());
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            GLFWGamepadState state = GLFWGamepadState.malloc(stack);
            if (!GLFW.glfwGetGamepadState(jid, state)) return null;
            byte[] buttons = new byte[PadRawGamepad.BUTTON_COUNT];
            ByteBuffer b = state.buttons();
            for (int i = 0; i < buttons.length && i < b.remaining(); i++) buttons[i] = b.get(i);
            float[] axes = new float[PadRawGamepad.AXIS_COUNT];
            FloatBuffer a = state.axes();
            for (int i = 0; i < axes.length && i < a.remaining(); i++) axes[i] = a.get(i);
            return PadRawGamepad.snapshot(identity.profile(), buttons, axes, null, swapNintendoFace);
        }
    }

    private void loadMappings() {
        if (mappingsLoaded) return;
        mappingsLoaded = true;
        Path file = FMLPaths.CONFIGDIR.get().resolve("integratedntwiki").resolve("gamecontrollerdb.txt");
        if (!Files.isRegularFile(file)) return;
        try {
            boolean ok;
            try (MemoryStack stack = MemoryStack.stackPush()) { // the ByteBuffer overload: the String overload is not in every LWJGL
                ok = GLFW.glfwUpdateGamepadMappings(stack.UTF8(Files.readString(file)));
            }
            WikiLog.info("Controller mappings from {}: {}", file, ok ? "loaded" : "rejected by GLFW");
        } catch (Exception e) {
            WikiLog.warn("Could not read {}: {}", file, e.toString());
        }
    }
}
