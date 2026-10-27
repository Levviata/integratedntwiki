import com.levviata.integratedntwiki.mcef.NativeFeatures;

/** NativeFeatures: reading the feature list the native library reports. */
public class NativeExtSelfTest {
    static int checks, failures;

    static void is(boolean got, boolean expected, String what) {
        checks++;
        if (got != expected) { failures++; System.out.println("FAIL: " + what + ": " + got + ", expected " + expected); }
    }

    public static void main(String[] args) {
        String info = "mcef-1+eaeb3d4 | frame-rate threaded-loop";
        is(NativeFeatures.has(info, "frame-rate"), true, "first feature");
        is(NativeFeatures.has(info, "threaded-loop"), true, "second feature");
        is(NativeFeatures.has(info, "frame"), false, "a prefix is not a feature");
        is(NativeFeatures.has(info, "rate"), false, "a suffix is not a feature");
        is(NativeFeatures.has(info, "mcef-1+eaeb3d4"), false, "the build id is not a feature");
        is(NativeFeatures.has(null, "frame-rate"), false, "upstream library (null info)");
        is(NativeFeatures.has("mcef-1", "frame-rate"), false, "no separator");
        is(NativeFeatures.has("mcef-1 |", "frame-rate"), false, "empty feature list");
        is(NativeFeatures.has("x |   frame-rate   ", "frame-rate"), true, "extra spaces");
        is("mcef-1+eaeb3d4".equals(NativeFeatures.buildId(info)), true, "build id");
        is(NativeFeatures.buildId(null) == null, true, "no build id for null");
        System.out.println("NativeExtSelfTest: " + checks + " checks, " + failures + " failures");
        System.exit(failures == 0 ? 0 : 1);
    }
}
