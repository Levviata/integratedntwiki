import com.levviata.integratedntwiki.browser.UrlInput;
import com.levviata.integratedntwiki.client.SearchMode;
import java.util.HashSet;
import java.util.Set;

/** Pure-logic checks for Phase 9 (no Minecraft). Run: see PHASE9.md. */
public class Phase9SelfTest {
    static int fail, pass;
    static void eq(String n, Object a, Object b) {
        if (a.equals(b)) pass++; else { fail++; System.out.println("FAIL " + n + ": " + a + " != " + b); }
    }
    public static void main(String[] x) {
        eq("H", SearchMode.of(false, false), SearchMode.NORMAL);
        eq("Ctrl+H", SearchMode.of(true, false), SearchMode.LIQUID);
        eq("Alt+H", SearchMode.of(false, true), SearchMode.LONG);
        eq("Ctrl+Alt+H", SearchMode.of(true, true), SearchMode.LONG_LIQUID);
        eq("NORMAL liquid", SearchMode.NORMAL.liquid(), false);
        eq("LIQUID liquid", SearchMode.LIQUID.liquid(), true);
        eq("LONG liquid", SearchMode.LONG.liquid(), false);
        eq("LONG_LIQUID liquid", SearchMode.LONG_LIQUID.liquid(), true);
        eq("LONG long", SearchMode.LONG.longRange(), true);
        eq("NORMAL long", SearchMode.NORMAL.longRange(), false);
        eq("key NORMAL", SearchMode.NORMAL.configKey(), "rangeSearch");
        eq("key LIQUID", SearchMode.LIQUID.configKey(), "liquidRangeSearch");
        eq("key LONG", SearchMode.LONG.configKey(), "longRangeSearch");
        eq("key LONG_LIQUID", SearchMode.LONG_LIQUID.configKey(), "liquidLongRangeSearch");
        Set<String> keys = new HashSet<>();
        for (SearchMode m : SearchMode.values()) keys.add(m.configKey());
        eq("four distinct config keys", keys.size(), 4);
        eq("stronger null", SearchMode.stronger(null, SearchMode.LIQUID), SearchMode.LIQUID);
        eq("stronger long over liquid", SearchMode.stronger(SearchMode.LIQUID, SearchMode.LONG), SearchMode.LONG);
        eq("stronger keeps", SearchMode.stronger(SearchMode.LONG_LIQUID, SearchMode.NORMAL), SearchMode.LONG_LIQUID);
        eq("title", UrlInput.encodeTitle("Steel Plate"), "Steel_Plate");
        eq("title special", UrlInput.encodeTitle("Gas (Natural)"), "Gas_%28Natural%29");
        eq("title unicode", UrlInput.encodeTitle("Uranium-235"), "Uranium-235");
        System.out.println(pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
