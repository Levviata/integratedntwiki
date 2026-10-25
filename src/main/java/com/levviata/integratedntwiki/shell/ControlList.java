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

        static Line heading(String text) { return new Line(Type.HEADING, text, "", "", false); }

        /** A key mapping row: clicking its key rebinds it ({@code id} is the mapping's name). */
        public boolean rebindable() { return type == Type.ROW && id != null; }
    }

    /** Where a key mapping's name ends when the loader cannot hold a modifier in the key (the text then says "see controls menu"). */
    public static final String CONTROLS_SUFFIX = ".controls";

    private ControlList() {}

    /** The mouse controls the browser window has (they are not key mappings, so nothing registers them): name and gesture. */
    public static List<String[]> mouseControls() {
        return List.of(
                new String[]{"Zoom page", "Ctrl + Wheel"},
                new String[]{"Browser size", "Ctrl + Wheel on the tabs / toolbar"},
                new String[]{"Close tab", "Middle click on the tab"},
                new String[]{"Tab menu", "Right click on the tab"},
                new String[]{"Move window", "Drag the tab bar"},
                new String[]{"Maximize / restore", "Double click the tab bar"},
                new String[]{"Back / Forward", "Mouse buttons 4 and 5"});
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
        for (Shortcuts.Described d : browser) out.add(new Line(Type.ROW, actionName(d.action()), d.keys(), "", false)); // the heading says where
        out.add(Line.heading(l.mouse()));
        for (String[] m : mouseControls()) out.add(new Line(Type.ROW, m[0], m[1], "", false));
        return out;
    }

    /** How many lines of {@code total} fit {@code rows} rows when scrolled {@code scroll} lines down, and the scroll clamped into range. */
    public static int clampScroll(int scroll, int total, int rows) {
        return Math.max(0, Math.min(scroll, Math.max(0, total - rows)));
    }
}
