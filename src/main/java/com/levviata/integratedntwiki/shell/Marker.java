package com.levviata.integratedntwiki.shell;

/**
 * A saved location inside a wiki page (Phase 8.5). Immutable and pure (no Minecraft or CEF types).
 * <p>
 * A marker belongs to the saved location, not to the tab that made it: it holds only the page address and where in the
 * page it points. Closing, duplicating or reordering tabs cannot touch it.
 *
 * @param id       short random id, unique within the store
 * @param name     what the user sees (default: the article and section, editable)
 * @param url      the page address without a {@code #fragment} (the position is the {@link Position}, not the fragment)
 * @param created  creation time, milliseconds since the epoch (0 when unknown)
 * @param position where in the page
 */
public record Marker(String id, String name, String url, long created, Position position) {

    /**
     * A position inside a page, described by what is in the page rather than by screen coordinates, so it survives
     * reloads, a restart, a different window size and small edits to the page. Offsets are CSS pixels (they do not
     * change with the page zoom). Restoring tries the parts in this order: the block of text, then the section, then
     * the scroll ratio; see {@link MarkerScripts}.
     *
     * @param anchor        id of the nearest heading above the position (the section), or "" before the first heading
     * @param heading       that heading's text, for the default name only ("" if none)
     * @param text          the start of the text block at the position (at most {@link MarkerCodec#MAX_TEXT} characters)
     * @param sectionOffset distance of the position below the heading's top
     * @param blockOffset   distance of the position below the text block's top (negative: a little context above it)
     * @param ratio         scroll position as a fraction of the scrollable height, 0..1 (last resort)
     * @param scrollY       absolute scroll position at capture (only used to tell two markers apart)
     */
    public record Position(String anchor, String heading, String text, int sectionOffset, int blockOffset, double ratio, int scrollY) {
        /** The top of the page. */
        public static final Position TOP = new Position("", "", "", 0, 0, 0, 0);
    }

    public Marker withName(String newName) {
        return new Marker(id, newName, url, created, position);
    }
}
