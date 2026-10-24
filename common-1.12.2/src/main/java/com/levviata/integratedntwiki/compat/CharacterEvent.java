package com.levviata.integratedntwiki.compat;

/** Stand-in for 26.x {@code CharacterEvent}: one typed UTF-16 character (LWJGL 2 delivers a {@code char}). */
public record CharacterEvent(int codepoint, int modifiers) {
}
