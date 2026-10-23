package com.levviata.integratedntwiki.client;

/**
 * Which of the four world searches a key press asks for. Pure (no Minecraft types) so it can be unit-tested.
 * <pre>
 *   H           NORMAL       block/entity, reach = rangeSearch
 *   Ctrl+H      LIQUID       liquid,       reach = liquidRangeSearch
 *   Alt+H       LONG         block/entity, reach = longRangeSearch
 *   Ctrl+Alt+H  LONG_LIQUID  liquid,       reach = liquidLongRangeSearch
 * </pre>
 * Declaration order is the priority used when several keys are pressed in the same tick (later wins).
 */
public enum SearchMode {
    NORMAL(false, false, "rangeSearch"),
    LIQUID(true, false, "liquidRangeSearch"),
    LONG(false, true, "longRangeSearch"),
    LONG_LIQUID(true, true, "liquidLongRangeSearch");

    private final boolean liquid, longRange;
    private final String configKey;

    SearchMode(boolean liquid, boolean longRange, String configKey) {
        this.liquid = liquid;
        this.longRange = longRange;
        this.configKey = configKey;
    }

    public boolean liquid() { return liquid; }
    public boolean longRange() { return longRange; }
    /** The config entry that holds this mode's reach (each mode has its own). */
    public String configKey() { return configKey; }

    /** Ctrl selects liquids, Alt selects long range. */
    public static SearchMode of(boolean ctrl, boolean alt) {
        return alt ? (ctrl ? LONG_LIQUID : LONG) : (ctrl ? LIQUID : NORMAL);
    }

    public static SearchMode stronger(SearchMode a, SearchMode b) {
        return a == null || b.ordinal() > a.ordinal() ? b : a;
    }
}
