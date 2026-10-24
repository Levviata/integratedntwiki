package com.levviata.integratedntwiki.compat;

import net.minecraft.client.resources.I18n;

/**
 * Stand-in for the 26.x {@code Component}: text that is either literal or a translation key resolved through the 1.12.2
 * language map when read (so a language change applies without rebuilding the widgets). 1.12.2 has no styled components in
 * the places the shared sources use, so only the plain-text API exists.
 */
public final class Component {
    private static final Component EMPTY = new Component("", null, null);

    private final String text;
    private final String key;
    private final Object[] args;

    private Component(String text, String key, Object[] args) {
        this.text = text;
        this.key = key;
        this.args = args;
    }

    public static Component literal(String text) {
        return new Component(text, null, null);
    }

    public static Component empty() {
        return EMPTY;
    }

    public static Component translatable(String key, Object... args) {
        return new Component(null, key, args);
    }

    public String getString() {
        if (key == null) return text;
        return I18n.format(key, args);
    }

    @Override
    public String toString() {
        return getString();
    }
}
