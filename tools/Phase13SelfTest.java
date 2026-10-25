import com.levviata.integratedntwiki.shell.KeyChordStore;
import com.levviata.integratedntwiki.shell.KeyRebind;
import java.nio.file.Files;
import java.nio.file.Path;

/** Key rebinding rules and the saved chords (pure; no Minecraft). */
public class Phase13SelfTest {
    static int pass, fail;

    static void check(boolean ok, String what) {
        if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); }
    }

    public static void main(String[] args) throws Exception {
        // modifier keys alone wait, Esc unbinds, anything else binds with the held modifiers
        check(KeyRebind.onKey(341, 2).kind() == KeyRebind.Kind.WAIT, "left Ctrl alone waits");
        check(KeyRebind.onKey(340, 1).kind() == KeyRebind.Kind.WAIT, "left Shift alone waits");
        check(KeyRebind.onKey(347, 0).kind() == KeyRebind.Kind.WAIT, "right Super alone waits");
        check(KeyRebind.onKey(256, 0).kind() == KeyRebind.Kind.UNBIND, "Esc unbinds");
        KeyRebind.Outcome o = KeyRebind.onKey(72, 2 | 4 | 8);
        check(o.kind() == KeyRebind.Kind.BIND && o.key() == 72 && o.mods() == 6, "Ctrl+Alt+H binds with Ctrl+Alt (Super is dropped)");
        check(KeyRebind.onKey(290, 0).mods() == 0, "F9 binds with no modifier");
        check(KeyRebind.modsText(6).equals("Ctrl + Alt + "), "modifier text order");
        check(KeyRebind.modsText(0).isEmpty(), "no modifier, no text");
        check(KeyRebind.lineAt(25, 20, 10, 0, 5) == 0, "row 0");
        check(KeyRebind.lineAt(45, 20, 10, 3, 10) == 5, "scrolled row");
        check(KeyRebind.lineAt(19, 20, 10, 0, 5) == -1, "above the body");
        check(KeyRebind.lineAt(200, 20, 10, 0, 5) == -1, "past the last line");

        // saved chords: kept while the key is the saved one, default rule otherwise
        Path dir = Files.createTempDirectory("chords");
        Path file = dir.resolve("sub").resolve("chords.properties");
        KeyChordStore c = new KeyChordStore(file);
        check(c.mods("a", 72, 72, 2) == 2, "default key keeps the default modifier");
        check(c.mods("a", 73, 72, 2) == 0, "another key drops the default modifier");
        c.set("a", 73, 4);
        check(c.mods("a", 73, 72, 2) == 4, "saved chord applies on its key");
        check(c.mods("a", 74, 72, 2) == 0, "saved chord does not follow a key changed elsewhere");
        check(c.mods("a", 72, 72, 2) == 2, "back on the default key: the default modifier");
        KeyChordStore again = new KeyChordStore(file);
        check(again.mods("a", 73, 72, 2) == 4, "chords survive a restart");
        Files.writeString(file, "bad=1\nworse=x,y\nok=5,1\n");
        KeyChordStore bad = new KeyChordStore(file);
        check(bad.mods("ok", 5, 0, 0) == 1 && bad.mods("bad", 1, 0, 0) == 0, "bad lines are skipped");

        System.out.println("phase 13: " + pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
