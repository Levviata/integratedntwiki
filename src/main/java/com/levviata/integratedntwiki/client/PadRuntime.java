package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.shell.PadCoexistence;
import com.levviata.integratedntwiki.shell.PadDiagnosticKeys;
import com.levviata.integratedntwiki.shell.PadControl;
import com.levviata.integratedntwiki.shell.PadBindings;
import com.levviata.integratedntwiki.shell.PadCapture;
import com.levviata.integratedntwiki.shell.PadIdentity;
import com.levviata.integratedntwiki.shell.PadLauncher;
import com.levviata.integratedntwiki.shell.PadLayout;
import com.levviata.integratedntwiki.shell.PadLog;
import com.levviata.integratedntwiki.shell.PadMapper;
import com.levviata.integratedntwiki.shell.PadTarget;
import com.levviata.integratedntwiki.shell.PadProfile;
import com.levviata.integratedntwiki.shell.PadService;
import com.levviata.integratedntwiki.shell.PadSettings;
import com.levviata.integratedntwiki.shell.PadSnapshot;
import com.levviata.integratedntwiki.shell.SimulatedPad;

/**
 * Phase 7: the per-frame driver. It picks the input (a real controller through {@link GlfwPadSource}, or the keyboard-simulated
 * one while the diagnostics option is on), and feeds it to the one {@link PadService}. While no browser window is the active
 * context nothing is read from the hardware at all.
 */
public final class PadRuntime {
    private static final ScreenPadTarget TARGET = new ScreenPadTarget();
    private static final GlfwPadSource SOURCE = new GlfwPadSource();
    private static final PadLog LOG = new PadLog(64);
    private static final SimulatedPad SIM = new SimulatedPad(PadProfile.XBOX);
    private static final PadDiagnosticKeys KEYS = new PadDiagnosticKeys(SIM);
    private static PadService service;
    private static boolean wasSimulated;
    private static boolean wasReady;
    private static final PadLauncher LAUNCHER = new PadLauncher();
    private static int launcherContext; // 0 = not listening, 1 = outside the browser window, 2 = inside it
    private static volatile boolean lookupPending; // the launcher + lookup chord: done by WikiEvents on its next tick
    private static String layoutText; // the controllerBindings text the active layout was read from

    private PadRuntime() {}

    static PadLog log() { return LOG; }
    static SimulatedPad simulated() { return SIM; }
    static PadDiagnosticKeys keys() { return KEYS; }
    static PadService service() { return service; }
    static ScreenPadTarget target() { return TARGET; }
    static GlfwPadSource source() { return SOURCE; }

    static boolean diagnostics() { return WikiConfig.CONTROLLER_ENABLED.get() && WikiConfig.CONTROLLER_DIAGNOSTICS.get(); }

    private static boolean failed;

    /**
     * Whether this mod reads the controller for the browser window (the master switch is on and nothing has failed). An integrated
     * controller mod uses this to decide who drives the window: this mod, or the other mod (see {@code client/controlify}).
     */
    public static boolean ownsBrowserWindow() {
        return !failed && WikiConfig.CONTROLLER_ENABLED.get();
    }

    /** Once per rendered frame. A fault here turns the controller layer off for the session (logged once), never the render loop. */
    public static void frame() {
        if (failed) return;
        try {
            step();
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            com.levviata.integratedntwiki.WikiLog.warn("Controller support stopped after an error: {}", e.toString());
            if (service != null) { try { service.releaseAll(now()); } catch (RuntimeException ignored) { /* already failing */ } }
            PadCoexistence.released();
        }
    }

    private static void step() {
        boolean simulated = diagnostics();
        if (!WikiConfig.CONTROLLER_ENABLED.get()) { // the master switch: off means nothing is read, sent or simulated, diagnostics included
            if (service != null) { service.releaseAll(now()); service = null; }
            launcherContext(0);
            if (wasReady) PadCoexistence.released();
            wasReady = false;
            return;
        }
        syncLayout();
        PadSettings settings = WikiConfig.padSettings();
        long now = now();
        boolean ready = TARGET.ready();
        if (PadCapture.active()) { // the Controls menu waits for a button: it gets the next press, the browser window gets nothing
            launcherContext(0);
            if (service != null) service.frame(PadSnapshot.NEUTRAL, now);
            PadCapture.offer(simulated && ready ? SIM.snapshot() : readPad(settings)); // also while the desktop window has the focus
            return;
        }
        if (service == null || !service.settings().equals(settings) || simulated != wasSimulated) {
            if (service != null) service.releaseAll(now);
            service = new PadService(settings, TARGET, LOG, simulated ? SIM.profile() : PadProfile.GENERIC);
            wasSimulated = simulated;
        }
        if (!ready) { // no browser window to drive: only the launcher button is read, and only while the game window has the focus
            service.frame(PadSnapshot.NEUTRAL, now);
            if (wasReady) { TARGET.reset(); PadCoexistence.released(); }
            wasReady = false;
            if (simulated || !TARGET.focused()) { launcherContext(0); return; }
            launcherContext(1);
            PadSnapshot pad = readPad(settings);
            PadLayout layout = PadBindings.layout();
            launch(LAUNCHER.update(PadLayout.pressed(pad, layout.launcher()), PadLayout.pressed(pad, layout.lookup()), now, true));
            return;
        }
        wasReady = true;
        if (simulated) {
            launcherContext(0);
            service.setProfile(SIM.profile(), now);
            service.frame(SIM.snapshot(), now);
            return;
        }
        launcherContext(2);
        PadSnapshot snap = readPad(settings);
        if (snap == null) { service.frame(PadSnapshot.NEUTRAL, now); LAUNCHER.update(false, now, false); return; }
        service.setProfile(padProfile, now);
        service.frame(snap, now);
        PadLayout layout = PadBindings.layout(); // inside: the tap is the button's own browser binding; only the hold acts here
        launch(LAUNCHER.update(PadLayout.pressed(snap, layout.launcher()), PadLayout.pressed(snap, layout.lookup()), now, false));
    }

    private static PadProfile padProfile = PadProfile.GENERIC;

    /** The pad now: from another controller mod that has it, else from the hardware; null when there is none. Sets {@link #padProfile}. */
    private static PadSnapshot readPad(PadSettings settings) {
        PadCoexistence.Reading external = PadCoexistence.read(settings.swapNintendoFace()); // another controller mod has the pad: read it there
        if (external != null) {
            padProfile = external.identity().profile();
            return external.snapshot();
        }
        PadSnapshot snap = SOURCE.poll(settings.swapNintendoFace());
        PadIdentity.Result id = SOURCE.identity();
        if (snap == null || id == null) return null;
        padProfile = id.profile();
        return snap;
    }

    /** A change of where the launcher listens drops a press in progress (the button must be released first). */
    private static void launcherContext(int context) {
        if (context != launcherContext) LAUNCHER.reset();
        launcherContext = context;
    }

    private static void launch(PadLauncher.Action action) {
        if (action == null) return;
        String what = switch (action) {
            case OPEN_BROWSER -> "Open the browser window";
            case OPEN_DESKTOP -> "Open the desktop window";
            case OPEN_WIKI -> "Wiki lookup";
        };
        PadControl button = PadBindings.layout().launcher();
        LOG.add(new PadLog.Entry(now(), button, button.name(), PadMapper.Kind.PRESS, 1, what, PadTarget.Outcome.Status.ACCEPTED, "launcher"));
        if (action == PadLauncher.Action.OPEN_WIKI) lookupPending = true; // the lookup needs the game's tick state: WikiEvents does it
        else TARGET.launch(action);
    }

    /** True once per launcher + lookup chord (WikiEvents runs the lookup, like the H key). */
    public static boolean takeLookup() {
        if (!lookupPending) return false;
        lookupPending = false;
        return true;
    }

    // ---- the player's controller layout (Controls menu)

    /** Reads the saved layout when the setting changed (also after an edit of the config file). */
    private static void syncLayout() {
        String text = WikiConfig.CONTROLLER_BINDINGS.get();
        if (text.equals(layoutText)) return;
        layoutText = text;
        PadBindings.setLayout(PadLayout.parse(text));
    }

    /**
     * Waits for the next controller press for {@code slot} (a {@link PadLayout} slot) and moves the slot there; {@code done} runs after
     * (render thread). Starting another capture replaces this one.
     */
    public static void capture(String slot, Runnable done) {
        PadCapture.begin(slot, c -> PadBindings.layout().accepts(slot, c), c -> {
            save(PadBindings.layout().assign(slot, c));
            done.run();
        });
    }

    public static void cancelCapture() { PadCapture.cancel(); }

    /** Puts {@code slot} back on its default control. */
    public static void resetSlot(String slot) {
        save(PadBindings.layout().reset(slot));
    }

    /** Every controller row back on its default button. */
    public static void resetAll() {
        save(PadLayout.defaults());
    }

    private static void save(PadLayout layout) {
        PadBindings.setLayout(layout);
        layoutText = layout.serialize();
        WikiConfig.CONTROLLER_BINDINGS.set(layoutText);
        WikiConfig.CONTROLLER_BINDINGS.save();
    }

    private static long now() { return System.nanoTime() / 1_000_000L; }
}
