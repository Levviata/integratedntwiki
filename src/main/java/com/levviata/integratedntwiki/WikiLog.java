package com.levviata.integratedntwiki;

import com.levviata.integratedntwiki.config.WikiConfig;

/**
 * The one place routine diagnostics go through. {@link #info} and {@link #debug} print nothing unless logging was switched on
 * ({@link LogPolicy}); {@link #warn} and {@link #error} always print, because they report failures that would otherwise be silent.
 * Use warn/error only for something that went wrong; use info/debug for lifecycle and "what just happened" messages.
 */
public final class WikiLog {
    private WikiLog() {}

    public static boolean enabled() {
        boolean config;
        try {
            config = WikiConfig.VERBOSE_LOGGING.get();
        } catch (RuntimeException e) { // the config is not loaded yet (early start-up), or this is not a game process
            config = false;
        }
        return LogPolicy.enabled(System::getProperty, System::getenv, config);
    }

    public static void info(String message, Object... args) {
        if (enabled()) IntegratedNTWiki.LOGGER.info(message, args);
    }

    public static void debug(String message, Object... args) {
        if (enabled()) IntegratedNTWiki.LOGGER.info("[debug] " + message, args); // Minecraft's default log level hides DEBUG, so it is shown at INFO
    }

    public static void warn(String message, Object... args) {
        IntegratedNTWiki.LOGGER.warn(message, args);
    }

    public static void error(String message, Object... args) {
        IntegratedNTWiki.LOGGER.error(message, args);
    }
}
