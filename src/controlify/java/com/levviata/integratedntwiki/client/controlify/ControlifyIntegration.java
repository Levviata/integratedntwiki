package com.levviata.integratedntwiki.client.controlify;

import com.levviata.integratedntwiki.WikiLog;
import com.levviata.integratedntwiki.client.PadRuntime;
import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import com.levviata.integratedntwiki.shell.PadCoexistence;
import dev.isxander.controlify.InputMode;
import dev.isxander.controlify.api.ControlifyApi;
import dev.isxander.controlify.api.entrypoint.ControlifyEntrypoint;
import dev.isxander.controlify.api.entrypoint.InitContext;
import dev.isxander.controlify.api.entrypoint.PreInitContext;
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
