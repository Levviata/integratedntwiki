package com.levviata.integratedntwiki.shell;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The Chromium keyboard shortcuts of the browser window (the "Chromium PC Controls" reference), as one table:
 * a GLFW key plus the Ctrl/Shift/Alt chord gives an {@link Action}, or nothing. Pure (no Minecraft or GLFW classes;
 * the numeric GLFW key and modifier values are stable and copied below) so the whole table can be tested.
 * <p>
 * A key that matches here belongs to the browser shell and is never also sent to the page or to Minecraft.
 * Esc is deliberately not in this table: what it does depends on what is currently open (see the screen).
 */
public final class Shortcuts {
    public enum Action {
        NEW_TAB, REOPEN_TAB, CLOSE_TAB, CLOSE_WINDOW, NEXT_TAB, PREVIOUS_TAB, SELECT_TAB, LAST_TAB,
        BACK, FORWARD, HOME, FOCUS_ADDRESS_BAR, CYCLE_PANES, CYCLE_PANES_REVERSE, RELOAD, HARD_RELOAD,
        FIND, FIND_NEXT, FIND_PREVIOUS, ZOOM_IN, ZOOM_OUT, ZOOM_RESET,
        /** Phase 8.5: Ctrl+D (Chrome's "bookmark this page") adds a marker at the top of the view; Ctrl+Shift+O (Chrome's bookmark manager) shows the marker panel. */
        ADD_MARKER, TOGGLE_MARKERS
    }

    /** @param tab for {@link Action#SELECT_TAB}: the 1-based tab number (1..8); otherwise 0 */
    public record Match(Action action, int tab) {}

    public static final int MOD_SHIFT = 1, MOD_CONTROL = 2, MOD_ALT = 4;
    private static final int CHORD = MOD_SHIFT | MOD_CONTROL | MOD_ALT;

    // GLFW key codes
    static final int K_0 = 48, K_1 = 49, K_8 = 56, K_9 = 57, K_EQUAL = 61, K_MINUS = 45;
    static final int K_D = 68, K_F = 70, K_G = 71, K_L = 76, K_O = 79, K_R = 82, K_T = 84, K_W = 87;
    static final int K_TAB = 258, K_RIGHT = 262, K_LEFT = 263, K_PAGE_UP = 266, K_PAGE_DOWN = 267, K_HOME = 268;
    static final int K_F4 = 293, K_F5 = 294, K_F6 = 295;
    static final int K_KP_0 = 320, K_KP_1 = 321, K_KP_8 = 328, K_KP_9 = 329, K_KP_SUBTRACT = 333, K_KP_ADD = 334;

    private Shortcuts() {}

    private static Match of(Action a) {
        return new Match(a, 0);
    }

    // ---- the table as a list (for the controls key map): asked of match() itself, so the list can never disagree with the table

    /** One chord of the table: pressing {@code key} with {@code modifiers} ({@code MOD_*} bits) does {@code action} (for SELECT_TAB: tab number {@code tab}). */
    public record Binding(Action action, int tab, int key, int modifiers) {}

    /** What an action is bound to, as text: {@code keys} lists its chords, e.g. "Ctrl+Tab / Ctrl+Page Down". */
    public record Described(Action action, String keys) {}

    /** Every chord {@link #match} accepts, found by asking it about every key and every Ctrl/Shift/Alt combination. Ordered by action. */
    public static List<Binding> bindings(int maxTabs) {
        List<Binding> out = new ArrayList<>();
        for (int key = 0; key <= 348; key++) {
            for (int mods = 0; mods <= CHORD; mods++) {
                Match m = match(key, mods, maxTabs);
                if (m != null) out.add(new Binding(m.action(), m.tab(), key, mods));
            }
        }
        out.sort(Comparator.comparingInt((Binding b) -> b.action().ordinal()).thenComparingInt(Binding::tab)
                .thenComparingInt(Binding::modifiers).thenComparingInt(Binding::key));
        return out;
    }

    /** The table grouped by action (in the order of {@link Action}), each with its chords written out. The tab keys collapse to a range. */
    public static List<Described> describe(int maxTabs) {
        Map<Action, List<Binding>> byAction = new EnumMap<>(Action.class);
        for (Binding b : bindings(maxTabs)) byAction.computeIfAbsent(b.action(), a -> new ArrayList<>()).add(b);
        List<Described> out = new ArrayList<>();
        for (Map.Entry<Action, List<Binding>> e : byAction.entrySet()) {
            List<String> chords = new ArrayList<>();
            if (e.getKey() == Action.SELECT_TAB) {
                chords.addAll(tabRanges(e.getValue()));
            } else {
                for (Binding b : e.getValue()) {
                    // Ctrl+Shift+= is the same press as Ctrl++ on most layouts: one entry is enough in the list
                    boolean zoom = e.getKey() == Action.ZOOM_IN || e.getKey() == Action.ZOOM_OUT;
                    if (zoom && (b.modifiers() & MOD_SHIFT) != 0 && e.getValue().stream().anyMatch(o -> o.key() == b.key() && o.modifiers() == (b.modifiers() & ~MOD_SHIFT))) continue;
                    chords.add(chordName(b.modifiers(), b.key()));
                }
            }
            out.add(new Described(e.getKey(), String.join(" / ", chords)));
        }
        return out;
    }

    /** Ctrl+1 to 8 and Ctrl+Num 1 to 8: one entry per key family, from the lowest to the highest tab number that exists. */
    private static List<String> tabRanges(List<Binding> bindings) {
        List<String> out = new ArrayList<>();
        for (boolean keypad : new boolean[]{false, true}) {
            Binding first = null, last = null;
            for (Binding b : bindings) {
                if ((b.key() >= K_KP_1) != keypad) continue;
                if (first == null) first = b;
                last = b;
            }
            if (first == null) continue;
            String from = chordName(first.modifiers(), first.key());
            out.add(first == last ? from : from + " to " + keyName(last.key()).replace("Num ", ""));
        }
        return out;
    }

    /** "Ctrl+Shift+T": modifiers in the order Ctrl, Shift, Alt, then the key. */
    public static String chordName(int modifiers, int key) {
        StringBuilder sb = new StringBuilder();
        if ((modifiers & MOD_CONTROL) != 0) sb.append("Ctrl+");
        if ((modifiers & MOD_SHIFT) != 0) sb.append("Shift+");
        if ((modifiers & MOD_ALT) != 0) sb.append("Alt+");
        return sb.append(keyName(key)).toString();
    }

    /** A GLFW key code as the text on the key. Layout-independent (these are the physical keys the table is written for). */
    public static String keyName(int key) {
        if ((key >= 'A' && key <= 'Z') || (key >= '0' && key <= '9')) return String.valueOf((char) key);
        if (key >= 290 && key <= 314) return "F" + (key - 289); // GLFW_KEY_F1 = 290
        if (key >= K_KP_0 && key <= K_KP_0 + 9) return "Num " + (key - K_KP_0);
        return switch (key) {
            case 32 -> "Space";
            case K_EQUAL -> "=";
            case K_MINUS -> "-";
            case 256 -> "Esc";
            case 257 -> "Enter";
            case K_TAB -> "Tab";
            case 259 -> "Backspace";
            case 260 -> "Insert";
            case 261 -> "Delete";
            case K_RIGHT -> "Right";
            case K_LEFT -> "Left";
            case 264 -> "Down";
            case 265 -> "Up";
            case K_PAGE_UP -> "Page Up";
            case K_PAGE_DOWN -> "Page Down";
            case K_HOME -> "Home";
            case 269 -> "End";
            case 330 -> "Num .";
            case 331 -> "Num /";
            case 332 -> "Num *";
            case K_KP_SUBTRACT -> "Num -";
            case K_KP_ADD -> "Num +";
            case 335 -> "Num Enter";
            default -> "Key " + key;
        };
    }

    /** @return the matching shortcut, or null when the key is not a browser shortcut (no tab limit: every Ctrl+digit exists) */
    public static Match match(int key, int modifiers) {
        return match(key, modifiers, Integer.MAX_VALUE);
    }

    /**
     * @param maxTabs the configured tab limit: Ctrl+N only exists for N up to it, and Ctrl+9 ("last tab") only when it is 9 or
     *                more. A disabled Ctrl+digit is no shortcut at all, so it is simply left to the page.
     */
    public static Match match(int key, int modifiers, int maxTabs) {
        int chord = modifiers & CHORD;
        boolean ctrl = chord == MOD_CONTROL, ctrlShift = chord == (MOD_CONTROL | MOD_SHIFT), alt = chord == MOD_ALT;
        // Zoom: Chrome accepts Ctrl+= and Ctrl+Shift+= (that is "+"), Ctrl+- and Ctrl+Shift+- (that is "_"), and the keypad.
        if (ctrl || ctrlShift) {
            if (key == K_EQUAL || key == K_KP_ADD) return of(Action.ZOOM_IN);
            if (key == K_MINUS || key == K_KP_SUBTRACT) return of(Action.ZOOM_OUT);
        }
        if (ctrl) {
            switch (key) {
                case K_T: return of(Action.NEW_TAB);
                case K_W: case K_F4: return of(Action.CLOSE_TAB);
                case K_TAB: case K_PAGE_DOWN: return of(Action.NEXT_TAB);
                case K_PAGE_UP: return of(Action.PREVIOUS_TAB);
                case K_R: return of(Action.RELOAD);
                case K_F5: return of(Action.HARD_RELOAD);
                case K_D: return of(Action.ADD_MARKER);
                case K_F: return of(Action.FIND);
                case K_G: return of(Action.FIND_NEXT);
                case K_L: return of(Action.FOCUS_ADDRESS_BAR);
                case K_0: case K_KP_0: return of(Action.ZOOM_RESET);
                case K_9: case K_KP_9: return maxTabs >= 9 ? of(Action.LAST_TAB) : null;
                default:
                    if (key >= K_1 && key <= K_8 && key - K_1 + 1 <= maxTabs) return new Match(Action.SELECT_TAB, key - K_1 + 1);
                    if (key >= K_KP_1 && key <= K_KP_8 && key - K_KP_1 + 1 <= maxTabs) return new Match(Action.SELECT_TAB, key - K_KP_1 + 1);
                    return null;
            }
        }
        if (ctrlShift) {
            switch (key) {
                case K_T: return of(Action.REOPEN_TAB);
                case K_W: return of(Action.CLOSE_WINDOW);
                case K_TAB: return of(Action.PREVIOUS_TAB);
                case K_R: return of(Action.HARD_RELOAD);
                case K_G: return of(Action.FIND_PREVIOUS);
                case K_O: return of(Action.TOGGLE_MARKERS);
                default: return null;
            }
        }
        if (alt) {
            switch (key) {
                case K_LEFT: return of(Action.BACK);
                case K_RIGHT: return of(Action.FORWARD);
                case K_HOME: return of(Action.HOME);
                case K_D: return of(Action.FOCUS_ADDRESS_BAR);
                default: return null;
            }
        }
        if (chord == 0) {
            if (key == K_F5) return of(Action.RELOAD);
            if (key == K_F6) return of(Action.CYCLE_PANES);
        } else if (chord == MOD_SHIFT && key == K_F6) {
            return of(Action.CYCLE_PANES_REVERSE);
        }
        return null;
    }
}
