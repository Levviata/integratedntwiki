package com.levviata.integratedntwiki.wiki;

/** A wiki failure with a player-readable message. */
public class WikiException extends RuntimeException {
    public enum Kind { NOT_FOUND, LOGIN_REQUIRED, OTHER }

    private final Kind kind;

    public WikiException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
