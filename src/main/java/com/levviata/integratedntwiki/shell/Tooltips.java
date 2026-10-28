package com.levviata.integratedntwiki.shell;

import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;

/**
 * Which tooltip belongs to what, for both shells (the Minecraft-drawn one and the Swing one show the same texts). Pure: it only
 * answers with language keys ({@code integratedntwiki.tip.*}); each shell translates them in the player's language and draws them.
 * A key that is not in the language file is simply not shown, so adding a button here without text never prints a raw key.
 */
public final class Tooltips {
    public static final String PREFIX = "integratedntwiki.tip.";

    /** The second line of a mod-key row's tooltip: what clicking its key does. */
    public static final String REBIND_KEY = PREFIX + "rebind";

    /** How long the pointer rests on something before its tooltip appears. */
    public static final long DELAY_MS = 500;

    private Tooltips() {}

    /**
     * The tooltip of a button or panel part, or null when it has none (page, tabs, frame, rows: see {@link #rowKey}).
     *
     * @param flag the part's state, where it has two: maximized (MAXIMIZE), loading (RELOAD), the URL bar pinned (URL_BUTTON)
     */
    public static String partKey(Part part, boolean flag) {
        String k = switch (part) {
            case TAB_CLOSE -> "tabClose";
            case NEW_TAB -> "newTab";
            case TAB_LIST -> "tabList";
            case MINIMIZE -> "minimize";
            case MAXIMIZE -> flag ? "restore" : "maximize";
            case CLOSE -> "close";
            case BACK -> "back";
            case FORWARD -> "forward";
            case RELOAD -> flag ? "stop" : "reload";
            case URL_BUTTON -> flag ? "urlBarUnpin" : "urlBar";
            case ZOOM_BUTTON -> "zoom";
            case ZOOM_OUT -> "zoomOut";
            case ZOOM_IN -> "zoomIn";
            case ZOOM_VALUE -> "zoomValue";
            case ZOOM_RESET -> "zoomReset";
            case MARKER_BUTTON -> "markers";
            case MARKER_ADD -> "markerAdd";
            case MARKER_DELETE -> "markerDelete";
            case KEYS_BUTTON -> "keys";
            case KEYS_CLOSE -> "keysClose";
            case FIND_PREVIOUS -> "findPrevious";
            case FIND_NEXT -> "findNext";
            case FIND_CLOSE -> "findClose";
            default -> null;
        };
        return k == null ? null : PREFIX + k;
    }

    /** The tooltip key of a mod key mapping by its name; the older versions name three of them {@code ….controls}, which has no text of its own. */
    public static String keyTip(String mappingName) {
        String n = mappingName.substring(ControlList.MOD_PREFIX.length());
        if (n.endsWith(".controls")) n = n.substring(0, n.length() - ".controls".length());
        return PREFIX + "key." + n;
    }

    /** The tooltip of one row of the Controls panel (what the control does), or null for headings and rows without an id. */
    public static String rowKey(ControlList.Line line) {
        if (line == null || line.type() != ControlList.Type.ROW || line.id() == null) return null;
        String id = line.id();
        if (id.startsWith(ControlList.MOD_PREFIX)) return keyTip(id);
        if (id.startsWith(ControlList.Line.PAD_ID)) return PREFIX + "pad"; // one text for every controller row: how to rebind it
        return PREFIX + id.toLowerCase(Locale.ROOT); // browser.<action>, mouse.<gesture>
    }

    /** Whether a row's tooltip also says its key can be clicked to rebind it. */
    public static boolean rebindHint(ControlList.Line line) {
        return line != null && line.rebindable() && !line.padRow(); // the controller rows' own tooltip already explains it
    }

    /** Breaks {@code text} into lines of at most {@code maxWidth} (by {@code width}), at spaces; explicit newlines stay. A word wider than the limit stays whole. */
    public static List<String> wrap(String text, int maxWidth, ToIntFunction<String> width) {
        List<String> out = new ArrayList<>();
        for (String paragraph : text.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                if (line.length() > 0 && width.applyAsInt(line + " " + word) > maxWidth) {
                    out.add(line.toString());
                    line.setLength(0);
                }
                if (line.length() > 0) line.append(' ');
                line.append(word);
            }
            out.add(line.toString());
        }
        return out;
    }
}
