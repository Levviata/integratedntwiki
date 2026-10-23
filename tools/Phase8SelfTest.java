import com.levviata.integratedntwiki.shell.PageKeys;
import com.levviata.integratedntwiki.shell.PageKeys.Clip;
import com.levviata.integratedntwiki.shell.Shortcuts;

/** Plain-Java checks for the Phase 8 pure pieces: which key chords are copy / cut / Shift+Backspace (Forward). */
public class Phase8SelfTest {
    static int checks, failures;
    static void eq(String what, Object actual, Object expected) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) { failures++; System.out.println("FAIL: " + what + " -> " + actual + ", expected " + expected); }
    }

    static final int C = Shortcuts.MOD_CONTROL, S = Shortcuts.MOD_SHIFT, A = Shortcuts.MOD_ALT;
    static final int NUM_LOCK = 32, CAPS_LOCK = 16; // GLFW reports these in the same bit field

    public static void main(String[] args) {
        eq("Ctrl+C", PageKeys.clip(67, C), Clip.COPY);
        eq("Ctrl+Insert", PageKeys.clip(260, C), Clip.COPY);
        eq("Ctrl+X", PageKeys.clip(88, C), Clip.CUT);
        eq("Shift+Delete", PageKeys.clip(261, S), Clip.CUT);
        eq("Ctrl+C with Num Lock on", PageKeys.clip(67, C | NUM_LOCK), Clip.COPY);
        eq("Ctrl+C with Caps Lock on", PageKeys.clip(67, C | CAPS_LOCK), Clip.COPY);
        eq("plain C is typing", PageKeys.clip(67, 0), null);
        eq("Ctrl+Shift+C is not copy (Chromium: inspect)", PageKeys.clip(67, C | S), null);
        eq("Ctrl+Alt+C (AltGr) is not copy", PageKeys.clip(67, C | A), null);
        eq("Ctrl+V is not bridged", PageKeys.clip(86, C), null);
        eq("Ctrl+A is not bridged", PageKeys.clip(65, C), null);
        eq("Delete alone", PageKeys.clip(261, 0), null);
        eq("Ctrl+Delete", PageKeys.clip(261, C), null);
        eq("Shift+Insert is paste, not copy", PageKeys.clip(260, S), null);

        eq("Shift+Backspace is the Forward chord", PageKeys.forwardChord(259, S), true);
        eq("Shift+Backspace with Caps Lock", PageKeys.forwardChord(259, S | CAPS_LOCK), true);
        eq("Backspace alone", PageKeys.forwardChord(259, 0), false);
        eq("Ctrl+Backspace (delete word)", PageKeys.forwardChord(259, C), false);
        eq("Ctrl+Shift+Backspace", PageKeys.forwardChord(259, C | S), false);
        eq("Shift+Delete is not the forward chord", PageKeys.forwardChord(261, S), false);

        // the browser shortcut table must not claim these keys (a match there would swallow them before the field or the bridge)
        for (int key : new int[] {67, 88, 86, 65, 260, 261, 259}) {
            eq("Shortcuts leaves key " + key + " with Ctrl to the field/page", Shortcuts.match(key, C), null);
        }
        eq("Shortcuts leaves Shift+Backspace alone", Shortcuts.match(259, S), null);
        // the existing tab shortcuts the tab menu shows are still what the menu says
        eq("Ctrl+T new tab", Shortcuts.match(84, C).action(), Shortcuts.Action.NEW_TAB);
        eq("Ctrl+R reload", Shortcuts.match(82, C).action(), Shortcuts.Action.RELOAD);
        eq("Ctrl+W close tab", Shortcuts.match(87, C).action(), Shortcuts.Action.CLOSE_TAB);
        eq("Ctrl+Shift+T reopen", Shortcuts.match(84, C | S).action(), Shortcuts.Action.REOPEN_TAB);
        eq("F5 reload", Shortcuts.match(294, 0).action(), Shortcuts.Action.RELOAD);
        eq("Alt+Left back", Shortcuts.match(263, A).action(), Shortcuts.Action.BACK);

        System.out.println(checks + " checks, " + failures + " failures");
        if (failures > 0) System.exit(1);
    }
}
