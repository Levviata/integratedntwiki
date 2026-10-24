package com.levviata.integratedntwiki.compat;

/**
 * 1.20.1 stand-in for 26.x {@code net.minecraft.client.input.CharacterEvent}. 1.20.1 delivers a UTF-16 {@code char};
 * a character outside the BMP arrives as two calls (high then low surrogate), each carried here as its own value.
 * The shared code turns it back into text with {@code Character.toChars}, which accepts a lone surrogate.
 */
public record CharacterEvent(int codepoint, int modifiers) {
}
