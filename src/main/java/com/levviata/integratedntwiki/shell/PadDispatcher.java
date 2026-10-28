package com.levviata.integratedntwiki.shell;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/**
 * Phase 7: turns {@link PadMapper.Event}s into {@link PadRequest}s through {@link PadBindings}, hands them to a {@link PadTarget},
 * and writes down what happened. Everything a real controller and a simulated one share ends here, so there is exactly one
 * implementation of "what does this input do". Pure.
 */
public final class PadDispatcher {
    private final PadSettings settings;
    private final PadTarget target;
    private final PadLog log;
    private PadProfile profile;
    private boolean fast;
    private final EnumSet<PadControl> mouseDown = EnumSet.noneOf(PadControl.class);
    private final Map<PadControl, Long> lastStick = new EnumMap<>(PadControl.class);
    private final Map<PadControl, double[]> scrollRemainder = new EnumMap<>(PadControl.class);
    private final EnumSet<PadControl> stickLogged = EnumSet.noneOf(PadControl.class);
    /** Scroll-step buttons (D-pad up / down) held past the repeat delay: they scroll smoothly every frame instead of in repeated jumps. */
    private final Map<PadControl, Long> smoothHeld = new EnumMap<>(PadControl.class);

    public PadDispatcher(PadSettings settings, PadTarget target, PadLog log, PadProfile profile) {
        this.settings = settings;
        this.target = target;
        this.log = log;
        this.profile = profile;
    }

    public void profile(PadProfile p) { this.profile = p; }

    /** Pointer-fast modifier held, for diagnostics. */
    public boolean fast() { return fast; }

    public void dispatch(List<PadMapper.Event> events) {
        for (PadMapper.Event e : events) dispatch(e);
    }

    public void dispatch(PadMapper.Event e) {
        PadBindings.Binding b = PadBindings.current(e.control());
        switch (e.kind()) {
            case STICK -> stick(e, b);
            case RELEASE -> release(e, b);
            case PRESS, REPEAT -> press(e, b);
        }
    }

    private void press(PadMapper.Event e, PadBindings.Binding b) {
        if (e.kind() == PadMapper.Kind.REPEAT && !b.repeats()) return; // defensive: the mapper only repeats what the table lets repeat
        if (e.kind() == PadMapper.Kind.REPEAT && b.op() == PadBindings.Op.SCROLL_STEP) {
            // a tap is one step (the PRESS); holding it past the repeat delay turns into a smooth scroll driven by tick(), not repeated jumps
            if (smoothHeld.putIfAbsent(e.control(), e.timeMs()) == null) {
                scrollRemainder.remove(e.control());
                log.add(entry(e, b, e.value(), PadTarget.Outcome.accepted("smooth scroll while held")));
            }
            return;
        }
        PadTarget.Outcome out;
        switch (b.op()) {
            case NONE -> out = PadTarget.Outcome.ignored(b.note());
            case POINTER_FAST -> { fast = true; out = PadTarget.Outcome.accepted("pointer speed x" + settings.pointerFastFactor()); }
            case MOUSE -> {
                out = target.accept(PadRequest.mouse(b.value(), true));
                if (out.status() == PadTarget.Outcome.Status.ACCEPTED) mouseDown.add(b.control());
            }
            case KEY -> out = target.accept(PadRequest.key(b.value(), b.modifiers(), b.operation()));
            case SCROLL_STEP -> out = target.accept(PadRequest.wheel(0, b.value()));
            case OPEN_CONTROLS -> out = target.accept(PadRequest.openControls());
            default -> out = PadTarget.Outcome.ignored("not a button operation");
        }
        log.add(entry(e, b, e.value(), out));
    }

    /**
     * Once per frame, after the frame's events: advances the smooth scroll of every scroll-step button that is held, at the same speed
     * as the right stick at full deflection ({@link PadSettings#scrollSpeed()} notches per second), in whole notches with the remainder carried over.
     */
    public void tick(long now) {
        for (Map.Entry<PadControl, Long> held : smoothHeld.entrySet()) {
            PadControl c = held.getKey();
            double dt = Math.min(0.1, Math.max(0, (now - held.getValue()) / 1000.0));
            held.setValue(now);
            PadBindings.Binding b = PadBindings.current(c);
            double[] rem = scrollRemainder.computeIfAbsent(c, k -> new double[2]);
            rem[1] += Math.signum(b.value()) * settings.scrollSpeed() * dt;
            double wy = rem[1] < 0 ? Math.ceil(rem[1]) : Math.floor(rem[1]);
            rem[1] -= wy;
            if (wy != 0) target.accept(PadRequest.wheel(0, wy));
        }
    }

    private void release(PadMapper.Event e, PadBindings.Binding b) {
        if (smoothHeld.remove(e.control()) != null) scrollRemainder.remove(e.control());
        if (b.op() == PadBindings.Op.POINTER_FAST) {
            fast = false;
            log.add(entry(e, b, 0, PadTarget.Outcome.accepted("pointer speed normal")));
        } else if (b.op() == PadBindings.Op.MOUSE && mouseDown.remove(b.control())) {
            log.add(entry(e, b, 0, target.accept(PadRequest.mouse(b.value(), false))));
        }
        // other releases carry no operation: they are not logged
    }

    private void stick(PadMapper.Event e, PadBindings.Binding b) {
        long last = lastStick.getOrDefault(e.control(), e.timeMs() - 16);
        double dt = Math.min(0.1, Math.max(0, (e.timeMs() - last) / 1000.0));
        lastStick.put(e.control(), e.timeMs());
        if (e.value() == 0) {
            lastStick.remove(e.control());
            scrollRemainder.remove(e.control());
            if (stickLogged.remove(e.control())) log.add(entry(e, b, 0, PadTarget.Outcome.accepted("centred")));
            return;
        }
        PadTarget.Outcome out;
        if (b.op() == PadBindings.Op.POINTER) {
            double k = settings.pointerSpeed() * dt * (fast ? settings.pointerFastFactor() : 1);
            out = target.accept(PadRequest.pointer(e.x() * k, e.y() * k));
        } else if (b.op() == PadBindings.Op.SCROLL) {
            double[] rem = scrollRemainder.computeIfAbsent(e.control(), c -> new double[2]);
            rem[0] += e.x() * settings.scrollSpeed() * dt;
            rem[1] += -e.y() * settings.scrollSpeed() * dt; // the stick's y grows downward; a wheel turn up is positive
            double wx = rem[0] < 0 ? Math.ceil(rem[0]) : Math.floor(rem[0]);
            double wy = rem[1] < 0 ? Math.ceil(rem[1]) : Math.floor(rem[1]);
            rem[0] -= wx;
            rem[1] -= wy;
            out = wx == 0 && wy == 0 ? PadTarget.Outcome.accepted("accumulating") : target.accept(PadRequest.wheel(wx, wy));
        } else {
            out = PadTarget.Outcome.ignored(b.note());
        }
        if (stickLogged.add(e.control())) log.add(entry(e, b, e.value(), out)); // log the start of a deflection, not every frame
    }

    /** Releases whatever the dispatcher still holds on the browser side (mouse buttons, the fast modifier). */
    public void releaseAll(long now) {
        for (PadControl c : new ArrayList<>(mouseDown)) {
            PadBindings.Binding b = PadBindings.current(c);
            log.add(new PadLog.Entry(now, c, profile.has(c) ? profile.cell(c) : c.specName(), PadMapper.Kind.RELEASE, 0, b.operation(),
                    PadTarget.Outcome.Status.ACCEPTED, "released with the controller layer: " + target.accept(PadRequest.mouse(b.value(), false)).status()));
        }
        mouseDown.clear();
        fast = false;
        lastStick.clear();
        scrollRemainder.clear();
        smoothHeld.clear();
        stickLogged.clear();
    }

    private PadLog.Entry entry(PadMapper.Event e, PadBindings.Binding b, double raw, PadTarget.Outcome out) {
        String printed = profile.has(e.control()) ? profile.cell(e.control()) : e.control().specName();
        return new PadLog.Entry(e.timeMs(), e.control(), printed, e.kind(), raw, b.operation(), out.status(), out.detail());
    }
}
