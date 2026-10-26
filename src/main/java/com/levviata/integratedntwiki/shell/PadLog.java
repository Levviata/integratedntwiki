package com.levviata.integratedntwiki.shell;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Phase 7: a bounded record of what the controller layer did with each input, for the diagnostics overlay and for tests. Pure. */
public final class PadLog {
    /**
     * @param printed  the label the active platform prints on the control ("× Cross", "A", "B"...)
     * @param raw      the value that arrived: 1/0 for buttons, the travel for triggers, the corrected length for sticks
     * @param operation the browser operation it resolved to, "None" if it has none
     */
    public record Entry(long timeMs, PadControl control, String printed, PadMapper.Kind kind, double raw, String operation,
                        PadTarget.Outcome.Status status, String detail) {}

    private final int capacity;
    private final ArrayDeque<Entry> entries = new ArrayDeque<>();
    private long total;

    public PadLog(int capacity) { this.capacity = Math.max(1, capacity); }

    public void add(Entry e) {
        if (entries.size() == capacity) entries.removeFirst();
        entries.addLast(e);
        total++;
    }

    public List<Entry> entries() { return new ArrayList<>(entries); }
    public Entry last() { return entries.peekLast(); }
    public long total() { return total; }
    public void clear() { entries.clear(); total = 0; }
}
