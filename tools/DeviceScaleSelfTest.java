import com.levviata.integratedntwiki.shell.DeviceScale;

/** DeviceScale: the ratio, and the 0x0 minimized-window case that used to crash with "/ by zero". */
public class DeviceScaleSelfTest {
    static int checks, failures;

    static void is(double got, double expected, String what) {
        checks++;
        if (got != expected) { failures++; System.out.println("FAIL: " + what + ": " + got + ", expected " + expected); }
    }

    public static void main(String[] args) {
        is(DeviceScale.of(2560, 1440, 2560, 1440, 1), 1, "same size is 1");
        is(DeviceScale.of(2560, 1440, 1280, 720, 1), 2, "retina-style 2x");
        is(DeviceScale.of(3840, 2160, 1920, 1080, 1), 2, "4k at 100% of a 1080p window is 2");
        is(DeviceScale.of(1920, 1080, 2560, 1440, 1), 1, "never below 1");
        is(DeviceScale.of(2560, 1440, 1707, 960, 1), 1, "fractional ratios round down (existing behaviour)");
        // a minimized window: GLFW reports 0x0 for both
        is(DeviceScale.of(0, 0, 0, 0, 1), 1, "0x0 window falls back (was: / by zero)");
        is(DeviceScale.of(0, 0, 0, 0, 2), 2, "0x0 window keeps the last known scale");
        is(DeviceScale.of(2560, 1440, 0, 1440, 2), 2, "zero width only");
        is(DeviceScale.of(2560, 1440, 2560, 0, 2), 2, "zero height only");
        is(DeviceScale.of(0, 1440, 2560, 1440, 2), 2, "zero framebuffer");
        is(DeviceScale.of(2560, 1440, -1, -1, 1), 1, "negative sizes");

        System.out.println("DeviceScaleSelfTest: " + checks + " checks, " + failures + " failures");
        System.exit(failures == 0 ? 0 : 1);
    }
}
