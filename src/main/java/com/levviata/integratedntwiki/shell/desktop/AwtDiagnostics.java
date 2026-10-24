package com.levviata.integratedntwiki.shell.desktop;

import java.util.List;
import java.util.Locale;

/**
 * Facts about {@code java.awt.headless} for the start-up log, to find out why the desktop window sometimes still needs
 * {@code -Djava.awt.headless=false}. Pure: it never touches an AWT class itself (the first AWT query pins the answer for the whole
 * run, so a diagnostic must not be the one that asks), and it does no logging (the caller decides).
 */
public final class AwtDiagnostics {
    public static final String PROPERTY = "java.awt.headless";
    public static final String NOT_PASSED = "(not passed to the JVM)";

    private AwtDiagnostics() {}

    /** What the process was launched with: the last {@code -Djava.awt.headless=...} (the JVM lets the last one win), or {@link #NOT_PASSED}. */
    public static String launchArgument(List<String> jvmArguments) {
        String found = NOT_PASSED;
        for (String argument : jvmArguments) {
            if (argument.startsWith("-D" + PROPERTY + "=") || argument.equals("-D" + PROPERTY)) found = argument;
        }
        return found;
    }

    /** The JVM's own input arguments, or an empty list when the management module is not there. */
    public static List<String> jvmArguments() {
        try {
            return java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments();
        } catch (RuntimeException | LinkageError e) {
            return List.of();
        }
    }

    public static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
    }

    /**
     * @param text    one log line
     * @param problem true when the desktop window cannot work in this run although the mod tried to allow it
     */
    public record Report(String text, boolean problem) {}

    /**
     * @param launch         {@link #launchArgument} (what the user / launcher passed)
     * @param atConstructor  the property when the mod constructor started, before the mod changed it (null = unset)
     * @param afterOverride  the property after {@link AwtMonitors#allowDesktop()} (null = unset)
     * @param awtDesktopOk   {@link AwtMonitors#available()} after the override: AWT's own answer, which it keeps for the whole run
     * @param mac            macOS: the mod deliberately leaves the property alone there
     */
    public static Report report(String launch, String atConstructor, String afterOverride, boolean awtDesktopOk, boolean mac) {
        String facts = "launch=" + launch + ", at mod construction java.awt.headless=" + atConstructor
                + ", after override java.awt.headless=" + afterOverride + ", AWT allows windows=" + awtDesktopOk;
        if (mac) return new Report("AWT headless check (macOS: property left alone): " + facts, false);

        boolean launchedFalse = launch.toLowerCase(Locale.ROOT).endsWith("=false");
        boolean changedBeforeUs = "true".equalsIgnoreCase(atConstructor) && !"true".equalsIgnoreCase(launchValue(launch));
        String who = changedBeforeUs
                ? " Something set it to true between JVM start and the mod constructor"
                        + (launchedFalse ? " (and overwrote the explicit false from the launch arguments)." : " (it was not set at launch; run once with -Djava.awt.headless=false to tell whether that is unconditional).")
                : "";

        if (awtDesktopOk) return new Report("AWT headless check OK: " + facts + "." + who, false);
        if ("false".equalsIgnoreCase(afterOverride)) {
            return new Report("AWT is still headless although java.awt.headless is now false: either AWT read the property earlier and kept "
                    + "the old answer (something touched AWT before the mod constructor), or this machine has no display (Linux without DISPLAY). "
                    + facts + "." + who, true);
        }
        return new Report("The mod could not clear java.awt.headless: " + facts + "." + who, true);
    }

    private static String launchValue(String launch) {
        int eq = launch.indexOf('=');
        return eq < 0 ? null : launch.substring(eq + 1);
    }
}
