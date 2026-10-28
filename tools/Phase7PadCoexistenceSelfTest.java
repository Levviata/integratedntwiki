import com.levviata.integratedntwiki.shell.PadCoexistence;
import com.levviata.integratedntwiki.shell.PadCoexistence.Mode;
import com.levviata.integratedntwiki.shell.PointerSync;
import java.util.ArrayDeque;

/**
 * Phase 7 coexistence with other controller mods: {@link PointerSync}, {@link PadCoexistence.ModeSwitch}, the peer hand-off, and a
 * frame-by-frame simulation of the conflict with Controlify.
 *
 * <p>The simulation's Controlify is a MODEL written from Controlify's source (isXander/Controlify 3.5.3, the 26.2 code path), not
 * Controlify itself: a cursor-move callback switches to mouse mode unless the mode is MIXED ({@code MouseHandlerMixin#onMouse}); controller
 * input while not in a controller mode switches back and skips that tick ({@code Controlify#tickActiveController}); every switch hides or
 * shows the cursor and, when hiding, parks it at -50, -50 ({@code Controlify#hideMouse}); more than 100 switches less than 20 s apart turn the
 * controller off ({@code Controlify#setInputMode}). Our side follows {@code ScreenPadTarget}: {@code glfwSetCursorPos} in normal mode comes
 * back as a cursor-move callback (GLFW 3.4 {@code win32_window.c}, {@code WM_MOUSEMOVE}). What this proves is the logic against that model;
 * it is not a run of the game.
 */
public class Phase7PadCoexistenceSelfTest {
    static int failed, checks;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) { failed++; System.out.println("FAIL " + what); }
    }

    public static void main(String[] a) {
        pointerSync(); modeSwitch(); registry(); simulation();
        System.out.println("Phase7PadCoexistenceSelfTest: " + checks + " checks, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    static void pointerSync() {
        double n = Double.NaN;
        check(PointerSync.decide(false, 100, 80, n, n, n, n, 800, 600) == PointerSync.Action.ADOPT, "no pointer yet, cursor inside: start at the cursor");
        check(PointerSync.decide(false, -50, -50, n, n, n, n, 800, 600) == PointerSync.Action.CENTER, "no pointer yet, cursor parked outside: start in the middle");
        check(PointerSync.decide(true, 300, 200, 100, 80, n, n, 800, 600) == PointerSync.Action.ADOPT, "the player moved the mouse: follow it");
        check(PointerSync.decide(true, 100, 80, 100, 80, n, n, 800, 600) == PointerSync.Action.KEEP, "cursor did not move: keep the pointer");
        check(PointerSync.decide(true, 400, 300, 100, 80, 400, 300, 800, 600) == PointerSync.Action.KEEP, "cursor is where our own move put it: keep");
        check(PointerSync.decide(true, -50, -50, 400, 300, 400, 300, 800, 600) == PointerSync.Action.KEEP, "cursor parked at -50,-50 by another mod: keep (no jump to the corner)");
        check(PointerSync.decide(true, 800, 10, 400, 300, n, n, 800, 600) == PointerSync.Action.KEEP, "x == width is outside the window: keep");
        check(PointerSync.decide(true, 0, 0, 400, 300, n, n, 800, 600) == PointerSync.Action.ADOPT, "the window's corner pixel is inside");
    }

    static void modeSwitch() {
        PadCoexistence.ModeSwitch s = new PadCoexistence.ModeSwitch();
        check(s.beforePointer(Mode.CONTROLLER) == Mode.MIXED, "controller mode: ask for mixed");
        s.switched(Mode.CONTROLLER);
        check(s.switchedAway(), "remembers the switch");
        check(s.beforePointer(Mode.MIXED) == null, "already mixed: nothing to do");
        check(s.release(Mode.MIXED) == Mode.CONTROLLER, "release puts controller mode back");
        check(!s.switchedAway() && s.release(Mode.MIXED) == null, "a second release does nothing");

        s.switched(Mode.KEYBOARD_MOUSE);
        check(s.release(Mode.MIXED) == Mode.KEYBOARD_MOUSE, "from mouse mode: mouse mode is put back");

        check(s.beforePointer(Mode.MIXED) == null, "mixed already (the player's own Controlify setting): never switched");
        check(s.release(Mode.MIXED) == null, "and never put back: the player's mixed mode stays");

        s.switched(Mode.CONTROLLER);
        check(s.release(Mode.KEYBOARD_MOUSE) == null, "the mode changed meanwhile: left alone");

        s.switched(Mode.CONTROLLER);
        s.switched(Mode.MIXED); // a later call must not overwrite what was found first
        check(s.release(Mode.MIXED) == Mode.CONTROLLER, "the first mode found is the one put back");
    }

    static void registry() {
        PadCoexistence.beforeSyntheticPointer(); // no peer: must not throw
        PadCoexistence.released();
        check(PadCoexistence.peerName() == null, "no peer registered by default");
        int[] calls = new int[2];
        PadCoexistence.register(new PadCoexistence.Peer() {
            public String name() { return "Test"; }
            public void beforeSyntheticPointer() { calls[0]++; }
            public void released() { calls[1]++; }
        });
        PadCoexistence.beforeSyntheticPointer();
        PadCoexistence.beforeSyntheticPointer();
        PadCoexistence.released();
        check(calls[0] == 2 && calls[1] == 1, "calls reach the registered peer");
        check("Test".equals(PadCoexistence.peerName()), "peer name");
        check(PadCoexistence.read(false) == null, "a peer without a controller of its own: this mod reads the hardware");
        com.levviata.integratedntwiki.shell.PadSnapshot snap = com.levviata.integratedntwiki.shell.PadSnapshot.builder().down(com.levviata.integratedntwiki.shell.PadControl.PRIMARY).build();
        com.levviata.integratedntwiki.shell.PadIdentity.Result id = com.levviata.integratedntwiki.shell.PadIdentity.identify("DualSense Wireless Controller", "");
        PadCoexistence.register(new PadCoexistence.Peer() {
            public String name() { return "Reader"; }
            public void beforeSyntheticPointer() {}
            public void released() {}
            public PadCoexistence.Reading read(boolean swap) { return new PadCoexistence.Reading(snap, id, "pad"); }
        });
        PadCoexistence.Reading r = PadCoexistence.read(false);
        check(r != null && r.snapshot() == snap && r.identity() == id, "a peer that has the controller supplies its state");
        PadCoexistence.register(null);
    }

    // ---- simulation

    /** Controlify as modelled from its source (see the class comment). Time in ticks; 20 ticks per second. */
    static final class ControlifyModel {
        Mode mode = Mode.CONTROLLER;
        boolean hasController = true, controllerOff, cursorHidden;
        int consecutive, switches;
        long lastSwitchTick = -1_000_000;
        long tick;
        final ArrayDeque<Runnable> tasks = new ArrayDeque<>(); // minecraft.execute(..) queue
        final Cursor cursor;

        ControlifyModel(Cursor cursor) { this.cursor = cursor; }

        /** The wrapped GLFW cursor-pos callback: queued, runs before the next tick. */
        void mouseEvent() {
            tasks.add(() -> {
                if (mode != Mode.MIXED) setInputMode(Mode.KEYBOARD_MOUSE);
                else cursorHidden = false; // showCursorTemporarily
            });
        }

        boolean setInputMode(Mode m) {
            if (mode == m) return false;
            if (m != Mode.KEYBOARD_MOUSE && !hasController) return false;
            mode = m;
            switches++;
            if (tick - lastSwitchTick < 20 * 20) consecutive++; else consecutive = 0; // Blaze3D.getTime() is in seconds: < 20 s
            lastSwitchTick = tick;
            boolean hide = m != Mode.KEYBOARD_MOUSE;
            cursorHidden = hide;
            if (hide) cursor.parked(-50, -50); // onMove(-50, -50): the screen and MouseHandler see it
            return true;
        }

        void tick(boolean controllerInput) {
            while (!tasks.isEmpty()) tasks.poll().run();
            tick++;
            if (controllerOff || !hasController) return; // no current controller: Controlify does not tick one
            if (controllerInput && mode == Mode.KEYBOARD_MOUSE) {
                setInputMode(Mode.CONTROLLER);
                return;
            }
            if (consecutive > 100) controllerOff = true; // "constantly giving input": the controller is disabled
        }
    }

    /** The window's cursor as MouseHandler reports it, plus the GLFW callback our own moves cause. */
    static final class Cursor {
        double x = 400, y = 300;
        ControlifyModel controlify;

        void warp(double nx, double ny) {
            if (nx == x && ny == y) return;
            x = nx; y = ny;
            controlify.mouseEvent(); // SetCursorPos -> WM_MOUSEMOVE -> cursor-pos callback
        }

        void parked(double nx, double ny) { x = nx; y = ny; } // Controlify calls MouseHandler.onMove directly: no GLFW callback
    }

    /** One simulated run: the stick held for {@code seconds}, the pointer drawn from ScreenPadTarget's logic. */
    static final class Run {
        final Cursor cursor = new Cursor();
        final ControlifyModel controlify = new ControlifyModel(cursor);
        final PadCoexistence.ModeSwitch modes = new PadCoexistence.ModeSwitch();
        final boolean integration, newSync;
        double px, py, seenX = Double.NaN, seenY = Double.NaN, warpX = Double.NaN, warpY = Double.NaN;
        boolean havePointer;
        int cornerJumps;

        Run(boolean integration, boolean newSync) {
            this.integration = integration;
            this.newSync = newSync;
            cursor.controlify = controlify;
        }

        void sync() {
            double cx = cursor.x, cy = cursor.y;
            if (newSync) {
                switch (PointerSync.decide(havePointer, cx, cy, seenX, seenY, warpX, warpY, 800, 600)) {
                    case ADOPT -> { px = cx; py = cy; havePointer = true; }
                    case CENTER -> { px = 400; py = 300; havePointer = true; }
                    case KEEP -> { }
                }
            } else { // the rule before this change
                boolean moved = cx != seenX || cy != seenY, ours = cx == warpX && cy == warpY;
                if (!havePointer || (moved && !ours)) { px = cx; py = cy; havePointer = true; }
            }
            if (px < 0 || py < 0) cornerJumps++;
            seenX = cx; seenY = cy;
        }

        void pointerFrame(int frame) {
            sync();
            px = Math.max(0, Math.min(799, px + ((frame / 100) % 2 == 0 ? 3 : -3)));
            py = Math.max(0, Math.min(599, py + 1 - (frame % 3)));
            if (integration) { // ControlifyIntegration#beforeSyntheticPointer
                Mode now = controlify.mode;
                Mode want = modes.beforePointer(now);
                if (want != null && controlify.setInputMode(want)) modes.switched(now);
            }
            warpX = px; warpY = py;
            cursor.warp(px, py);
        }

        void simulate(double seconds) {
            int frames = (int) (seconds * 60);
            for (int f = 0; f < frames; f++) {
                pointerFrame(f);
                if (f % 3 == 2) controlify.tick(true); // 60 fps, 20 ticks per second, the stick is held
            }
            // then the stick is let go for a second: Controlify's faulty-input check only runs on a tick that does not switch modes
            for (int t = 0; t < 20; t++) controlify.tick(false);
        }
    }

    static void simulation() {
        Run before = new Run(false, false);
        before.simulate(10);
        check(before.controlify.controllerOff, "model check: without the integration Controlify turns the controller off once the stick is let go (mode flipped every tick)");
        check(before.controlify.switches > 100, "model check: without the integration the mode flips more than 100 times in 10 s (" + before.controlify.switches + ")");
        check(before.cornerJumps > 0, "model check: the old pointer rule follows the parked cursor into the corner");

        Run syncOnly = new Run(false, true);
        syncOnly.simulate(10);
        check(syncOnly.cornerJumps == 0, "new pointer rule alone: no jump to the parked position");
        check(syncOnly.controlify.controllerOff, "new pointer rule alone does not stop the mode flipping (the integration is needed for that)");

        Run with = new Run(true, true);
        with.simulate(10);
        check(!with.controlify.controllerOff, "with the integration Controlify keeps the controller");
        check(with.controlify.switches <= 2, "with the integration Controlify's mode changes at most twice (" + with.controlify.switches + ")");
        check(with.controlify.mode == Mode.MIXED, "with the integration Controlify is in mixed mode while the pointer moves");
        check(with.cornerJumps == 0, "with the integration the pointer never jumps to the parked position");
        check(!with.controlify.cursorHidden, "with the integration the cursor is visible while the pointer moves");

        // letting go (window closed): Controlify's mode is put back
        Mode back = with.modes.release(with.controlify.mode);
        check(back == Mode.CONTROLLER, "on release, the controller mode found at the start is put back");

        // the player starts in mouse mode (opened the window with the keyboard), then picks up the controller
        Run fromMouse = new Run(true, true);
        fromMouse.controlify.mode = Mode.KEYBOARD_MOUSE;
        fromMouse.simulate(10);
        check(!fromMouse.controlify.controllerOff && fromMouse.controlify.switches <= 2, "starting in mouse mode: at most two switches (" + fromMouse.controlify.switches + ")");
        check(fromMouse.controlify.mode == Mode.MIXED, "starting in mouse mode: ends in mixed mode while the pointer moves");

        // Controlify has no controller of its own (only this mod sees the pad): nothing to switch, nothing flips
        Run noPad = new Run(true, true);
        noPad.controlify.hasController = false;
        noPad.controlify.mode = Mode.KEYBOARD_MOUSE;
        noPad.simulate(5);
        check(noPad.controlify.mode == Mode.KEYBOARD_MOUSE && !noPad.modes.switchedAway(), "Controlify without a controller: left in mouse mode, nothing to put back");
    }
}
