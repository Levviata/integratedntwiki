package com.levviata.integratedntwiki.client.controlify;

import com.levviata.integratedntwiki.WikiLog;
import com.levviata.integratedntwiki.client.PadRuntime;
import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import com.levviata.integratedntwiki.shell.PadCoexistence;
import com.levviata.integratedntwiki.shell.PadIdentity;
import com.levviata.integratedntwiki.shell.PadRawSdl;
import dev.isxander.controlify.InputMode;
import dev.isxander.controlify.api.ControlifyApi;
import dev.isxander.controlify.api.entrypoint.ControlifyEntrypoint;
import dev.isxander.controlify.api.entrypoint.InitContext;
import dev.isxander.controlify.api.entrypoint.PreInitContext;
import dev.isxander.controlify.controller.ControllerEntity;
import dev.isxander.controlify.controller.input.ControllerState;
import dev.isxander.controlify.controller.input.GamepadInputs;
import dev.isxander.controlify.controller.input.InputComponent;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import dev.isxander.controlify.screenop.ScreenProcessorProvider;

/**
 * Optional integration with Controlify (NeoForge 26.2 only, compiled from {@code src/controlify}, which no other target builds). Controlify
 * finds this class through Java's service loader ({@code META-INF/services/dev.isxander.controlify.api.entrypoint.ControlifyEntrypoint}),
 * the registration its documentation gives for NeoForge; without Controlify nothing ever loads it, so it adds no dependency.
 *
 * <p>It makes sure the browser window has exactly one controller owner:
 * <ul>
 *   <li>This mod's controller support on (the default): {@link BrowserScreenProcessor} keeps Controlify out of the browser window
 *       (no focus navigation, no Enter on A, no closing on B, no virtual mouse), and while this mod moves the cursor Controlify is kept in
 *       its mixed input mode, because each cursor move reaches Controlify as a mouse movement and would otherwise flip it to mouse mode
 *       and back on every frame (Controlify turns a controller off after 100 such flips in 20 s).</li>
 *   <li>This mod's controller support off ({@code controllerEnabled = false}): the window is left to Controlify's virtual mouse, which
 *       drives it through Minecraft's own mouse handler like any other screen.</li>
 * </ul>
 * While Controlify has a controller, the pad is read from Controlify ({@link #read}) instead of from GLFW: Controlify opens it through
 * SDL's HIDAPI driver, which switches a DualSense to its extended reports, after which the system gamepad API GLFW uses sees no input
 * (seen in game: the browser window did not react to the controller at all). One reader per device.
 * <p>
 * Only Controlify's public API ({@code api} package, {@link InputMode} which that API returns) and its documented screen-operation API
 * ({@code ScreenProcessor}, {@code ScreenProcessorProvider}) are used.
 */
public final class ControlifyIntegration implements ControlifyEntrypoint, PadCoexistence.Peer {
    private final PadCoexistence.ModeSwitch modes = new PadCoexistence.ModeSwitch();
    private boolean failed;

    @Override
    public void onControlifyPreInit(PreInitContext context) {
        ScreenProcessorProvider.registerProvider(ChromiumProofScreen.class, BrowserScreenProcessor::new);
        PadCoexistence.register(this); // runs inside Controlify's mod constructor: nothing here may touch this mod's config yet (logged on the first tick)
    }

    @Override
    public void onControlifyInit(InitContext context) {}

    @Override
    public void onControllersDiscovered(ControlifyApi controlify) {}

    @Override
    public String name() { return "Controlify"; }

    /** Render thread, right before this mod moves the cursor. */
    @Override
    public void beforeSyntheticPointer() {
        if (failed) return;
        try {
            ControlifyApi api = ControlifyApi.get();
            PadCoexistence.Mode now = mode(api.currentInputMode());
            PadCoexistence.Mode want = modes.beforePointer(now);
            if (want != null && api.setInputMode(InputMode.MIXED)) modes.switched(now); // false: Controlify has no current controller
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    /** Render thread: this mod stopped driving the browser window. */
    @Override
    public void released() {
        if (failed || !modes.switchedAway()) return;
        try {
            ControlifyApi api = ControlifyApi.get();
            PadCoexistence.Mode back = modes.release(mode(api.currentInputMode()));
            if (back != null) api.setInputMode(back == PadCoexistence.Mode.CONTROLLER ? InputMode.CONTROLLER : InputMode.KEYBOARD_MOUSE);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    /** SDL_GAMEPAD_BUTTON_* index for each Controlify gamepad button (Controlify's SDL driver fills them 1:1 from those buttons). */
    private static final Identifier[] BUTTONS = new Identifier[PadRawSdl.BUTTON_COUNT];

    static {
        BUTTONS[PadRawSdl.BTN_SOUTH] = GamepadInputs.SOUTH_BUTTON;
        BUTTONS[PadRawSdl.BTN_EAST] = GamepadInputs.EAST_BUTTON;
        BUTTONS[PadRawSdl.BTN_WEST] = GamepadInputs.WEST_BUTTON;
        BUTTONS[PadRawSdl.BTN_NORTH] = GamepadInputs.NORTH_BUTTON;
        BUTTONS[PadRawSdl.BTN_BACK] = GamepadInputs.BACK_BUTTON;
        BUTTONS[PadRawSdl.BTN_GUIDE] = GamepadInputs.GUIDE_BUTTON;
        BUTTONS[PadRawSdl.BTN_START] = GamepadInputs.START_BUTTON;
        BUTTONS[PadRawSdl.BTN_LEFT_STICK] = GamepadInputs.LEFT_STICK_BUTTON;
        BUTTONS[PadRawSdl.BTN_RIGHT_STICK] = GamepadInputs.RIGHT_STICK_BUTTON;
        BUTTONS[PadRawSdl.BTN_LEFT_SHOULDER] = GamepadInputs.LEFT_SHOULDER_BUTTON;
        BUTTONS[PadRawSdl.BTN_RIGHT_SHOULDER] = GamepadInputs.RIGHT_SHOULDER_BUTTON;
        BUTTONS[PadRawSdl.BTN_DPAD_UP] = GamepadInputs.DPAD_UP_BUTTON;
        BUTTONS[PadRawSdl.BTN_DPAD_DOWN] = GamepadInputs.DPAD_DOWN_BUTTON;
        BUTTONS[PadRawSdl.BTN_DPAD_LEFT] = GamepadInputs.DPAD_LEFT_BUTTON;
        BUTTONS[PadRawSdl.BTN_DPAD_RIGHT] = GamepadInputs.DPAD_RIGHT_BUTTON;
        BUTTONS[PadRawSdl.BTN_MISC1] = GamepadInputs.MISC_1_BUTTON;
        BUTTONS[PadRawSdl.BTN_TOUCHPAD] = GamepadInputs.TOUCHPAD_1_BUTTON;
    }

    private String lastUid;
    private PadIdentity.Result identity;

    /** Render thread, once per frame while the browser window is driven by this mod. Null: Controlify has no controller in use. */
    @Override
    public PadCoexistence.Reading read(boolean swapNintendoFace) {
        if (failed) return null;
        try {
            Optional<ControllerEntity> current = ControlifyApi.get().getCurrentController();
            if (current.isEmpty()) return null;
            ControllerEntity c = current.get();
            Optional<InputComponent> input = c.input();
            if (input.isEmpty()) return null;
            ControllerState s = input.get().rawStateNow(); // before Controlify's dead zones: this mod applies its own
            boolean[] buttons = new boolean[PadRawSdl.BUTTON_COUNT];
            for (int i = 0; i < BUTTONS.length; i++) if (BUTTONS[i] != null) buttons[i] = s.isButtonDown(BUTTONS[i]);
            short[] axes = new short[PadRawSdl.AXIS_COUNT];
            axes[PadRawSdl.AXIS_LEFT_X] = stick(s, GamepadInputs.LEFT_STICK_AXIS_RIGHT, GamepadInputs.LEFT_STICK_AXIS_LEFT);
            axes[PadRawSdl.AXIS_LEFT_Y] = stick(s, GamepadInputs.LEFT_STICK_AXIS_DOWN, GamepadInputs.LEFT_STICK_AXIS_UP);
            axes[PadRawSdl.AXIS_RIGHT_X] = stick(s, GamepadInputs.RIGHT_STICK_AXIS_RIGHT, GamepadInputs.RIGHT_STICK_AXIS_LEFT);
            axes[PadRawSdl.AXIS_RIGHT_Y] = stick(s, GamepadInputs.RIGHT_STICK_AXIS_DOWN, GamepadInputs.RIGHT_STICK_AXIS_UP);
            axes[PadRawSdl.AXIS_LEFT_TRIGGER] = toShort(s.getAxisState(GamepadInputs.LEFT_TRIGGER_AXIS));
            axes[PadRawSdl.AXIS_RIGHT_TRIGGER] = toShort(s.getAxisState(GamepadInputs.RIGHT_TRIGGER_AXIS));
            String uid = c.uid();
            if (identity == null || !uid.equals(lastUid)) {
                lastUid = uid;
                identity = PadIdentity.identify(c.name(), c.guid());
                WikiLog.info("Controller read through Controlify: '{}' -> {}", c.name(), identity.describe());
            }
            return new PadCoexistence.Reading(PadRawSdl.snapshot(identity.profile(), buttons, axes, swapNintendoFace), identity, c.name());
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return null;
        }
    }

    /** Controlify splits each stick axis into two non-negative halves (SDL's sign: right and down positive). */
    private static short stick(ControllerState s, Identifier positive, Identifier negative) {
        return toShort(s.getAxisState(positive) - s.getAxisState(negative));
    }

    private static short toShort(float v) {
        return (short) Math.round(Math.max(-1f, Math.min(1f, v)) * 32767f);
    }

    /** Whether the browser window is driven by this mod (true) or left to Controlify (false). Read every time, so a config change applies. */
    static boolean thisModDrives() {
        return PadRuntime.ownsBrowserWindow();
    }

    private static PadCoexistence.Mode mode(InputMode m) {
        return switch (m) {
            case KEYBOARD_MOUSE -> PadCoexistence.Mode.KEYBOARD_MOUSE;
            case CONTROLLER -> PadCoexistence.Mode.CONTROLLER;
            case MIXED -> PadCoexistence.Mode.MIXED;
        };
    }

    private void fail(Throwable e) {
        failed = true;
        WikiLog.warn("The Controlify integration stopped after an error; controller input in the browser window may conflict with Controlify: {}", e.toString());
    }
}
