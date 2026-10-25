import com.levviata.integratedntwiki.shell.desktop.AwtDiagnostics;
import java.util.List;

/** Pure checks for the java.awt.headless start-up diagnostic (formatting and classification only; no AWT is touched). */
public class HeadlessDiagnosticsSelfTest {
    static int pass, fail;
    static void check(String name, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); } }

    public static void main(String[] a) {
        String np = AwtDiagnostics.NOT_PASSED;
        check("no argument -> not passed", AwtDiagnostics.launchArgument(List.of("-Xmx2G", "-Dfoo=bar")).equals(np));
        check("argument found", AwtDiagnostics.launchArgument(List.of("-Xmx2G", "-Djava.awt.headless=false")).equals("-Djava.awt.headless=false"));
        check("last one wins", AwtDiagnostics.launchArgument(List.of("-Djava.awt.headless=true", "-Djava.awt.headless=false")).equals("-Djava.awt.headless=false"));
        check("empty list -> not passed", AwtDiagnostics.launchArgument(List.of()).equals(np));

        // healthy: nothing touched it, the override took
        var r = AwtDiagnostics.report(np, null, "false", true, false);
        check("healthy: no problem", !r.problem() && r.text().contains("OK"));
        check("healthy: nothing changed it", !r.text().contains("Something set"));

        // minecraft (or a loader) set it to true when it was not passed, mod override worked
        r = AwtDiagnostics.report(np, "true", "false", true, false);
        check("set before us, not passed: reported", !r.problem() && r.text().contains("Something set it to true") && r.text().contains("not set at launch"));

        // explicit false was overwritten before the constructor
        r = AwtDiagnostics.report("-Djava.awt.headless=false", "true", "false", true, false);
        check("explicit false overwritten: reported", r.text().contains("overwrote the explicit false"));

        // the failure this investigation is about: AWT cached true before the mod ran
        r = AwtDiagnostics.report(np, "true", "false", false, false);
        check("cached earlier: problem", r.problem() && r.text().contains("read the property earlier"));
        check("cached earlier: names the no-display alternative", r.text().contains("no display"));

        // launched with false and still fine
        r = AwtDiagnostics.report("-Djava.awt.headless=false", "false", "false", true, false);
        check("launch false: ok, nothing changed", !r.problem() && !r.text().contains("Something set"));

        // mac is never a problem report
        r = AwtDiagnostics.report(np, "true", "true", false, true);
        check("mac: left alone, no problem", !r.problem() && r.text().contains("macOS"));

        // property cannot be cleared at all
        r = AwtDiagnostics.report(np, null, null, false, false);
        check("unset after override: problem", r.problem() && r.text().contains("could not clear"));

        check("jvmArguments never null", AwtDiagnostics.jvmArguments() != null);
        System.out.println("HeadlessDiagnosticsSelfTest: " + pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
