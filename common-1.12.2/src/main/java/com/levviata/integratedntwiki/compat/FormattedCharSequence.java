package com.levviata.integratedntwiki.compat;

/** Stand-in for the 26.x {@code FormattedCharSequence}: the password box shows the characters {@code forward} returns. */
public final class FormattedCharSequence {
    private final String text;

    private FormattedCharSequence(String text) {
        this.text = text;
    }

    public static FormattedCharSequence forward(String text, Style style) {
        return new FormattedCharSequence(text);
    }

    @Override
    public String toString() {
        return text;
    }
}
