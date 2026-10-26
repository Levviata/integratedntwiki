package com.levviata.integratedntwiki.shell;

/**
 * Phase 7: whatever carries out {@link PadRequest}s. The game's implementation drives the browser window through its own mouse and
 * key methods; the tests use one that records. The mapping code never knows which. Pure.
 */
public interface PadTarget {
    /** What happened to a request (or to an input that never became one). */
    record Outcome(Status status, String detail) {
        public enum Status {
            /** Done: the browser window took it. */
            ACCEPTED,
            /** Nothing to do: the input has no browser operation, or does nothing in this state. */
            IGNORED,
            /** There is an operation but it could not run now (no browser window, history empty ...). */
            BLOCKED
        }

        public static Outcome accepted(String detail) { return new Outcome(Status.ACCEPTED, detail); }
        public static Outcome ignored(String detail) { return new Outcome(Status.IGNORED, detail); }
        public static Outcome blocked(String detail) { return new Outcome(Status.BLOCKED, detail); }
    }

    /** True while a browser window is the active context and the game window has the OS focus: only then is controller input used. */
    boolean ready();

    Outcome accept(PadRequest request);

    /** A short description of where requests go right now, for diagnostics ("tab 2 of 3, page has the keyboard"). */
    String context();
}
