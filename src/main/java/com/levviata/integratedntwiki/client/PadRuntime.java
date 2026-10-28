package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.shell.PadCoexistence;
import com.levviata.integratedntwiki.shell.PadDiagnosticKeys;
import com.levviata.integratedntwiki.shell.PadIdentity;
import com.levviata.integratedntwiki.shell.PadLog;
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
        if (!ready) { // nothing is read from the hardware while there is no browser window to drive
            service.frame(PadSnapshot.NEUTRAL, now);
            if (wasReady) { TARGET.reset(); PadCoexistence.released(); }
            wasReady = false;
            return;
        }
        wasReady = true;
        if (simulated) {
            service.setProfile(SIM.profile(), now);
            service.frame(SIM.snapshot(), now);
            return;
        }
        PadCoexistence.Reading external = PadCoexistence.read(settings.swapNintendoFace()); // another controller mod has the pad: read it there
        if (external != null) {
            service.setProfile(external.identity().profile(), now);
            service.frame(external.snapshot(), now);
            return;
        }
        PadSnapshot snap = SOURCE.poll(settings.swapNintendoFace());
        PadIdentity.Result id = SOURCE.identity();
        if (snap == null || id == null) { service.frame(PadSnapshot.NEUTRAL, now); return; }
        service.setProfile(id.profile(), now);
        service.frame(snap, now);
    }

    private static long now() { return System.nanoTime() / 1_000_000L; }
}
