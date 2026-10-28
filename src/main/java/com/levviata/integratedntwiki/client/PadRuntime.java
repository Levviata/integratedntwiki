package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.shell.PadCoexistence;
import com.levviata.integratedntwiki.shell.PadDiagnosticKeys;
import com.levviata.integratedntwiki.shell.PadControl;
import com.levviata.integratedntwiki.shell.PadIdentity;
import com.levviata.integratedntwiki.shell.PadLauncher;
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
        PadSettings settings = WikiConfig.padSettings();
        long now = now();
        boolean ready = TARGET.ready();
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
            launch(LAUNCHER.update(pad != null && pad.down(PadControl.SECONDARY_MENU), now, true));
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
        launch(LAUNCHER.update(snap.down(PadControl.SECONDARY_MENU), now, false)); // inside: the tap is the browser's own binding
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
        String what = action == PadLauncher.Action.OPEN_BROWSER ? "Open the browser window" : "Open the desktop window";
        LOG.add(new PadLog.Entry(now(), PadControl.SECONDARY_MENU, PadControl.SECONDARY_MENU.name(), action == PadLauncher.Action.OPEN_BROWSER
                ? PadMapper.Kind.RELEASE : PadMapper.Kind.PRESS, 1, what, PadTarget.Outcome.Status.ACCEPTED, "launcher"));
        TARGET.launch(action);
    }

    private static long now() { return System.nanoTime() / 1_000_000L; }
}
