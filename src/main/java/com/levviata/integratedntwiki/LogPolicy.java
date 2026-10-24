package com.levviata.integratedntwiki;

import java.util.function.Function;

/**
 * Decides whether diagnostic (debug / info / routine) logging is on. Pure, so it can be tested without Minecraft.
 * Off by default. Any one of these turns it on, with no source change:
 * <ul>
 *   <li>JVM argument {@code -Dintegratedntwiki.debug=true};</li>
 *   <li>environment variable {@code INTEGRATEDNTWIKI_DEBUG=true};</li>
 *   <li>client config entry {@code verboseLogging = true}.</li>
 * </ul>
 */
public final class LogPolicy {
    public static final String PROPERTY = "integratedntwiki.debug";
    public static final String ENV = "INTEGRATEDNTWIKI_DEBUG";

    private LogPolicy() {}

    public static boolean enabled(String property, String env, boolean configFlag) {
        return configFlag || truthy(property) || truthy(env);
    }

    /** Reads the JVM property and the environment through the given lookups (tests pass maps). */
    public static boolean enabled(Function<String, String> properties, Function<String, String> environment, boolean configFlag) {
        return enabled(properties.apply(PROPERTY), environment.apply(ENV), configFlag);
    }

    static boolean truthy(String v) {
        if (v == null) return false;
        String s = v.strip().toLowerCase(java.util.Locale.ROOT);
        return s.equals("true") || s.equals("1") || s.equals("yes") || s.equals("on");
    }
}
