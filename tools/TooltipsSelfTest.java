import com.levviata.integratedntwiki.shell.ControlList;
import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import com.levviata.integratedntwiki.shell.Shortcuts;
import com.levviata.integratedntwiki.shell.Tooltips;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Every tooltip key the code can ask for must have text in en_us.json, and the wrapping must hold. Run from the repository root. */
public class TooltipsSelfTest {
    static int failed;

    static void check(boolean ok, String what) {
        if (!ok) { failed++; System.out.println("FAIL " + what); }
    }

    public static void main(String[] a) throws Exception {
        String lang = Files.readString(Path.of("src/main/resources/assets/integratedntwiki/lang/en_us.json"));
        List<String> keys = new ArrayList<>();
        for (Part p : Part.values()) for (boolean flag : new boolean[]{false, true}) {
            String k = Tooltips.partKey(p, flag);
            if (k != null) keys.add(k);
        }
        // every row the Controls panel can show: the mod mappings the code registers, every browser shortcut, every mouse gesture
        for (String m : new String[]{"openWiki", "openWikiLiquid", "openWikiLong", "chromiumTest", "toggleUrlBar", "openControlList", "openDesktopShell"})
            keys.add(Tooltips.rowKey(new ControlList.Line(ControlList.Type.ROW, "x", "y", "", false, ControlList.MOD_PREFIX + m)));
        ControlList.Labels l = new ControlList.Labels("t", "g", "b", "m", "u", "c", "a", "i", "n");
        for (ControlList.Line line : ControlList.build(List.of(), Shortcuts.describe(8), l)) {
            String k = Tooltips.rowKey(line);
            if (line.type() == ControlList.Type.ROW) { check(k != null, "row without a tooltip key: " + line.left()); keys.add(k); }
            else check(k == null, "heading with a tooltip key: " + line.left());
        }
        keys.add(Tooltips.REBIND_KEY);
        // the controller rows (Phase 7): rebindable by a controller button, one tooltip that explains how
        for (ControlList.Line line : ControlList.controller("Controller")) {
            if (line.type() != ControlList.Type.ROW || line.id() == null) continue;
            check(line.rebindable() && line.padRow(), "controller row with an id is rebindable: " + line.left());
            check(!Tooltips.rebindHint(line), "controller row gets the key-rebind hint: " + line.left());
            keys.add(Tooltips.rowKey(line));
        }
        keys.add("integratedntwiki.keys.pressPad");
        // every option of the config screen has a tooltip and a label of its own (not only the ones whose comment happens to read well)
        String cfg = Files.readString(Path.of("src/main/java/com/levviata/integratedntwiki/config/WikiConfig.java"));
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\.define\\w*\\(\\s*\"(\\w+)\"").matcher(cfg);
        int options = 0;
        while (m.find()) {
            options++;
            keys.add("integratedntwiki.configuration." + m.group(1));
            keys.add("integratedntwiki.configuration." + m.group(1) + ".tooltip");
        }
        check(options >= 25, "config options found: " + options);
        for (String k : keys) check(k != null && lang.contains("\"" + k + "\""), "no text for " + k);
        System.out.println(keys.size() + " tooltip keys checked");

        // only mod mappings can be rebound, the browser and mouse rows only carry an id for their tooltip
        for (ControlList.Line line : ControlList.build(List.of(), Shortcuts.describe(8), l)) check(!line.rebindable(), "browser/mouse row is rebindable: " + line.left());
        check(new ControlList.Line(ControlList.Type.ROW, "x", "y", "", false, ControlList.MOD_PREFIX + "openWiki").rebindable(), "mod mapping not rebindable");
        check(Tooltips.partKey(Part.CONTENT, false) == null && Tooltips.partKey(Part.NONE, false) == null, "page / nothing must have no tooltip");
        check(!Tooltips.partKey(Part.MAXIMIZE, true).equals(Tooltips.partKey(Part.MAXIMIZE, false)), "maximize / restore share a tooltip");

        List<String> w = Tooltips.wrap("one two three\nfour", 9, String::length);
        check(w.equals(List.of("one two", "three", "four")), "wrap: " + w);
        check(Tooltips.wrap("supercalifragilistic", 5, String::length).equals(List.of("supercalifragilistic")), "a long word stays whole");
        check(Tooltips.wrap("", 5, String::length).equals(List.of("")), "empty text");
        System.out.println(failed == 0 ? "TooltipsSelfTest OK" : failed + " FAILED");
        if (failed != 0) System.exit(1);
    }
}
