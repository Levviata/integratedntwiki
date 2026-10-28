package com.levviata.integratedntwiki.shell;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The controls key map as plain lines, for both shells (the Minecraft-drawn one and the Swing one draw the same list). Pure: no
 * Minecraft or Swing types. What goes in is read from the game at the moment the panel opens (the registered key mappings, the
 * browser shortcut table), so a rebinding, a new mapping or a conflict shows up without this class knowing about any of them.
 */
public final class ControlList {
    /** The mod prefix of a key mapping's name ({@code key.integratedntwiki.openWiki}). */
    public static final String MOD_PREFIX = "key.integratedntwiki.";

    /** A key mapping as the game reports it. {@code conflicts} names the other mappings that share its key and context. */
    public record Entry(String id, String name, String keys, boolean unbound, List<String> conflicts) {
        public Entry { conflicts = conflicts == null ? List.of() : List.copyOf(conflicts); }
    }

    /** Text the screens supply, translated, so this class has no language of its own. {@code conflictWith} is written in front of the names ("Conflicts with"). */
    public record Labels(String title, String gameKeys, String browserKeys, String mouse, String unbound, String conflictWith,
                         String anywhere, String inBrowser, String none) {}

    public enum Type { HEADING, ROW, EMPTY }

    /** {@code left}: the control; {@code right}: its keys; {@code note}: where it works (and what it clashes with); {@code warn}: unbound or in conflict. */
    public record Line(Type type, String left, String right, String note, boolean warn, String id) {
        public Line(Type type, String left, String right, String note, boolean warn) { this(type, left, right, note, warn, null); }

        /** The id of a browser shortcut row ({@code browser.new_tab}): only names the row (for its tooltip), nothing to rebind. */
        public static final String BROWSER_ID = "browser.";
        /** The id of a mouse row ({@code mouse.zoom_page}). */
        public static final String MOUSE_ID = "mouse.";
        /** The id of a controller row: {@code pad.} + its {@link PadLayout} slot ({@code pad.DPAD_LEFT}, {@code pad.launcher}). */
        public static final String PAD_ID = "pad.";

        static Line heading(String text) { return new Line(Type.HEADING, text, "", "", false); }

        /** A mod key mapping row: clicking its key rebinds it ({@code id} is the mapping's name). Browser and mouse rows have ids too, for tooltips only. */
        public boolean rebindable() { return type == Type.ROW && id != null && (id.startsWith(MOD_PREFIX) || id.startsWith(PAD_ID)); }

        /** A controller row: rebound by pressing a controller button, not a key. */
        public boolean padRow() { return type == Type.ROW && id != null && id.startsWith(PAD_ID); }

        /** The {@link PadLayout} slot of a controller row. */
        public String padSlot() { return padRow() ? id.substring(PAD_ID.length()) : null; }
    }

    /** Where a key mapping's name ends when the loader cannot hold a modifier in the key (the text then says "see controls menu"). */
    public static final String CONTROLS_SUFFIX = ".controls";

    private ControlList() {}

    /** The mouse controls the browser window has (they are not key mappings, so nothing registers them): name, gesture and a short id. */
    public static List<String[]> mouseControls() {
        return List.of(
                new String[]{"Zoom page", "Ctrl + Wheel", "zoom_page"},
                new String[]{"Browser size", "Ctrl + Wheel on the tabs / toolbar", "browser_size"},
                new String[]{"Close tab", "Middle click on the tab", "close_tab"},
                new String[]{"Tab menu", "Right click on the tab", "tab_menu"},
                new String[]{"Move window", "Drag the tab bar", "move_window"},
                new String[]{"Maximize / restore", "Double click the tab bar", "maximize"},
                new String[]{"Back / Forward", "Mouse buttons 4 and 5", "back_forward"});
    }

    /** "FOCUS_ADDRESS_BAR" -> "Focus address bar". */
    public static String actionName(Shortcuts.Action action) {
        String s = action.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Where a mod mapping works: the URL-bar toggle only inside the browser window, the rest anywhere. */
    static boolean browserOnly(String id) {
        return id.equals(MOD_PREFIX + "toggleUrlBar");
    }

    public static List<Line> build(List<Entry> game, List<Shortcuts.Described> browser, Labels l) {
        List<Line> out = new ArrayList<>();
        out.add(Line.heading(l.gameKeys()));
        if (game.isEmpty()) out.add(new Line(Type.EMPTY, l.none(), "", "", false));
        for (Entry e : game) {
            boolean clash = !e.conflicts().isEmpty();
            String where = browserOnly(e.id()) ? l.inBrowser() : l.anywhere();
            if (clash) where = l.conflictWith() + " " + String.join(", ", e.conflicts()); // the clash is what matters here: it takes the context column
            out.add(new Line(Type.ROW, e.name(), e.unbound() ? l.unbound() : e.keys(), where, e.unbound() || clash, e.id()));
        }
        out.add(Line.heading(l.browserKeys()));
        for (Shortcuts.Described d : browser) out.add(new Line(Type.ROW, actionName(d.action()), d.keys(), "", false, Line.BROWSER_ID + d.action().name().toLowerCase(Locale.ROOT))); // the heading says where
        out.add(Line.heading(l.mouse()));
        for (String[] m : mouseControls()) out.add(new Line(Type.ROW, m[0], m[1], "", false, Line.MOUSE_ID + m[2]));
        return out;
    }

    /**
     * Phase 7: the controller section, one row per logical input in the player's layout ({@link PadBindings#layout()}): what it does in the
     * browser window, and the label printed on it for each platform (DualSense, Xbox, Switch 2; identical labels shown once), then the two
     * launcher rows. Rows with an operation are rebindable ({@code pad.} ids): clicking one and pressing another control moves the operation
     * there (a swap, see {@link PadLayout#assign}).
     */
    public static List<Line> controller(String heading) {
        PadLayout layout = PadBindings.layout();
        List<Line> out = new ArrayList<>();
        out.add(Line.heading(heading));
        for (PadControl c : PadControl.values()) {
            PadBindings.Binding b = layout.of(c);
            PadControl slot = null;
            for (PadControl s : layout.slots()) if (layout.controlOf(s) == c) slot = s;
            boolean none = b.op() == PadBindings.Op.NONE || slot == null;
            String note = none ? "no browser action" : slot == c ? c.specName() : c.specName() + " (moved)";
            out.add(new Line(Type.ROW, none ? c.specName() : b.operation(), labels(c), note, false, none ? null : Line.PAD_ID + slot.name()));
        }
        out.add(new Line(Type.ROW, "Launcher button (with the lookup button)", labels(layout.launcher()),
                "alone: nothing here; with the lookup button: see below", false, Line.PAD_ID + PadLayout.LAUNCHER));
        out.add(new Line(Type.ROW, "Wiki lookup (tap) / desktop window (hold 1 s)", labels(layout.launcher()) + " + " + labels(layout.lookup()),
                "tap: like H, in game and menus; hold: anywhere", false, Line.PAD_ID + PadLayout.LOOKUP));
        return out;
    }

    /** The labels printed on a control on each platform, identical ones once ("× Cross / A / B"). */
    static String labels(PadControl c) {
        List<String> labels = new ArrayList<>();
        for (PadProfile p : new PadProfile[]{PadProfile.PLAYSTATION, PadProfile.XBOX, PadProfile.SWITCH2})
            if (p.has(c) && !labels.contains(p.cell(c))) labels.add(p.cell(c));
        return labels.isEmpty() ? c.specName() : String.join(" / ", labels);
    }

    /** How many lines of {@code total} fit {@code rows} rows when scrolled {@code scroll} lines down, and the scroll clamped into range. */
    public static int clampScroll(int scroll, int total, int rows) {
        return Math.max(0, Math.min(scroll, Math.max(0, total - rows)));
    }
}
