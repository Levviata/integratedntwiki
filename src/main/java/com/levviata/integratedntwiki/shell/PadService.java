package com.levviata.integratedntwiki.shell;

import java.util.List;

/**
 * Phase 7: the single pipeline every controller input goes through, real or simulated: snapshot -> {@link PadMapper} ->
 * {@link PadDispatcher} -> {@link PadTarget}. A real controller feeds it from the gamepad API, the diagnostics keyboard and the tests
 * feed it from a {@link SimulatedPad}; there is no other route to the browser window, so there is one mapping implementation to
 * trust. Pure.
 */
public final class PadService {
    private final PadSettings settings;
    private final PadTarget target;
    private final PadLog log;
    private final PadMapper mapper;
    private final PadDispatcher dispatcher;
    private PadProfile profile;
    private boolean wasReady;
    private PadSnapshot last = PadSnapshot.NEUTRAL;

    public PadService(PadSettings settings, PadTarget target, PadLog log, PadProfile profile) {
        this.settings = settings;
        this.target = target;
        this.log = log;
        this.profile = profile;
        this.mapper = new PadMapper(settings, c -> PadBindings.currentRepeatMs(c, settings));
        this.dispatcher = new PadDispatcher(settings, target, log, profile);
    }

    public PadProfile profile() { return profile; }
    public PadLog log() { return log; }
    public PadSettings settings() { return settings; }
    public PadSnapshot lastSnapshot() { return last; }
    public PadMapper mapper() { return mapper; }
    public PadDispatcher dispatcher() { return dispatcher; }
    public PadTarget target() { return target; }

    /** Switches the controller type (a different pad was connected, or the diagnostics changed it). Everything held is released first. */
    public void setProfile(PadProfile p, long now) {
        if (p == profile) return;
        releaseAll(now);
        profile = p;
        dispatcher.profile(p);
    }

    /**
     * One update. While the browser window is not the active context (or the game lacks OS focus) nothing is dispatched, whatever is
     * held is released, and what is held then stays ignored until it is let go: coming back to the window with a button down does not click.
     */
    public void frame(PadSnapshot snap, long now) {
        last = snap;
        boolean ready = target.ready();
        if (!ready) {
            if (wasReady) releaseAll(now);
            wasReady = false;
            return;
        }
        wasReady = true;
        List<PadMapper.Event> events = mapper.update(snap, now);
        dispatcher.dispatch(events);
        dispatcher.tick(now);
    }

    public void releaseAll(long now) {
        dispatcher.dispatch(mapper.releaseAll(now));
        dispatcher.releaseAll(now);
    }
}
