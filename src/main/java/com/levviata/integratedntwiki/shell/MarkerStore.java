package com.levviata.integratedntwiki.shell;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * All saved markers, in memory, kept in step with a {@link Backend} (the mod config in the game). Pure: the rules live
 * here and are unit-tested; the screen only shows what this holds. Render thread only.
 * <p>
 * Every change is written to the backend straight away, so closing the browser or the game never loses one. Reading is
 * forgiving ({@link MarkerCodec#decode}): unreadable lines are skipped and counted, never fatal.
 */
public final class MarkerStore {
    /** Where the lines are kept. Either call may throw (config not loaded, disk full): the store reports it, never crashes. */
    public interface Backend {
        List<String> load();
        void save(List<String> lines);
    }

    public static final int MAX_MARKERS = 200;
    /** Two markers in one block of text this close together are the same place. */
    static final int SAME_BLOCK_PX = 60, SAME_SPOT_PX = 24;

    public enum Status { ADDED, DUPLICATE, FULL, NO_ADDRESS, UNAVAILABLE }

    /** @param marker the marker that was added, or the existing one it duplicates; @param saved false when the backend refused the write */
    public record AddResult(Status status, Marker marker, boolean saved) {}

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Backend backend;
    private final List<Marker> markers = new ArrayList<>();
    private boolean loaded;
    private int skipped;

    public MarkerStore(Backend backend) {
        this.backend = backend;
    }

    // ---- loading

    /**
     * (Re)reads the backend, replacing what is in memory (so a config edited by hand shows up). A backend that cannot
     * be read leaves memory as it was and reports false; nothing is ever written until a read has succeeded, so an
     * unreadable config cannot be overwritten by an almost empty list.
     */
    public boolean refresh() {
        List<String> lines;
        try {
            lines = backend.load();
        } catch (RuntimeException e) {
            return false;
        }
        List<Marker> read = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        int bad = 0;
        if (lines != null) {
            for (String line : lines) {
                if (read.size() >= MAX_MARKERS) {
                    bad++;
                    continue;
                }
                Optional<Marker> m = MarkerCodec.decode(line, newId(ids));
                if (m.isEmpty()) {
                    bad++;
                    continue;
                }
                Marker mk = m.get();
                if (!ids.add(mk.id())) mk = new Marker(newId(ids), mk.name(), mk.url(), mk.created(), mk.position()); // a repeated id gets a fresh one
                ids.add(mk.id());
                read.add(mk);
            }
        }
        markers.clear();
        markers.addAll(read);
        skipped = bad;
        loaded = true;
        return true;
    }

    /** Whether the backend has been read successfully at least once (the toolbar indicator only counts once it has). */
    public boolean isLoaded() { return loaded; }

    private boolean ensureLoaded() {
        return loaded || refresh();
    }

    /** Lines that could not be read at the last load (corrupt, a newer format, or an address the browser may not open). */
    public int skippedAtLoad() { return skipped; }

    // ---- reading

    public int size() {
        ensureLoaded();
        return markers.size();
    }

    public List<Marker> all() {
        ensureLoaded();
        return Collections.unmodifiableList(new ArrayList<>(markers));
    }

    public Marker find(String id) {
        ensureLoaded();
        for (Marker m : markers) if (m.id().equals(id)) return m;
        return null;
    }

    /** Markers of the page {@code currentUrl} first (top to bottom), then the others in the order they were made. */
    public List<Marker> ordered(String currentUrl) {
        ensureLoaded();
        String here = MarkerCodec.canonicalUrl(currentUrl);
        List<Marker> onPage = new ArrayList<>(), rest = new ArrayList<>();
        for (Marker m : markers) (here != null && m.url().equals(here) ? onPage : rest).add(m);
        onPage.sort(Comparator.comparingDouble((Marker m) -> m.position().ratio()).thenComparingInt(m -> m.position().scrollY()));
        onPage.addAll(rest);
        return onPage;
    }

    public int countFor(String url) {
        ensureLoaded();
        String here = MarkerCodec.canonicalUrl(url);
        if (here == null) return 0;
        int n = 0;
        for (Marker m : markers) if (m.url().equals(here)) n++;
        return n;
    }

    // ---- changing

    /**
     * Adds a marker made from a page capture. A marker at the same place as an existing one is not added (the existing
     * one is returned). The name is the default name made unique, unless {@code name} is given.
     */
    public AddResult add(String url, Marker.Position position, String pageTitle, long now) {
        String canonical = MarkerCodec.canonicalUrl(url);
        if (canonical == null) return new AddResult(Status.NO_ADDRESS, null, true);
        if (!ensureLoaded()) return new AddResult(Status.UNAVAILABLE, null, false); // never write over a config that could not be read
        Marker probe = new Marker("", "", canonical, now, position);
        for (Marker m : markers) if (sameLocation(m, probe)) return new AddResult(Status.DUPLICATE, m, true);
        if (markers.size() >= MAX_MARKERS) return new AddResult(Status.FULL, null, true);
        Set<String> ids = new HashSet<>();
        List<String> names = new ArrayList<>();
        for (Marker m : markers) {
            ids.add(m.id());
            names.add(m.name());
        }
        String name = MarkerNames.unique(MarkerNames.defaultName(canonical, position.heading(), pageTitle), names);
        Marker added = new Marker(newId(ids), name, canonical, now, position);
        markers.add(added);
        return new AddResult(Status.ADDED, added, persist());
    }

    /** @return false when there is no such marker or the name is empty after cleaning; see {@link #lastSaveFailed()} for the write */
    public boolean rename(String id, String newName) {
        ensureLoaded();
        String name = MarkerCodec.cleanText(newName, MarkerCodec.MAX_NAME);
        if (name.isEmpty()) return false;
        for (int i = 0; i < markers.size(); i++) {
            if (markers.get(i).id().equals(id)) {
                markers.set(i, markers.get(i).withName(name));
                persist();
                return true;
            }
        }
        return false;
    }

    public boolean delete(String id) {
        ensureLoaded();
        boolean removed = markers.removeIf(m -> m.id().equals(id));
        if (removed) persist();
        return removed;
    }

    private boolean lastSaveFailed;

    /** Whether the most recent change could not be written (it is still in memory for this session). */
    public boolean lastSaveFailed() { return lastSaveFailed; }

    private boolean persist() {
        List<String> lines = new ArrayList<>(markers.size());
        for (Marker m : markers) lines.add(MarkerCodec.encode(m));
        try {
            backend.save(lines);
            lastSaveFailed = false;
            return true;
        } catch (RuntimeException e) {
            lastSaveFailed = true;
            return false;
        }
    }

    // ---- what "the same place" means

    /**
     * Same page, and the same block of text in the same section (and, inside one very long block, nearly the same
     * spot); or, for a place with no readable text, the same section and nearly the same offset.
     */
    public static boolean sameLocation(Marker a, Marker b) {
        if (!a.url().equals(b.url())) return false;
        Marker.Position p = a.position(), q = b.position();
        if (!p.anchor().equals(q.anchor())) return false;
        if (!p.text().isEmpty() && !q.text().isEmpty()) {
            return p.text().equals(q.text()) && Math.abs(p.blockOffset() - q.blockOffset()) <= SAME_BLOCK_PX;
        }
        if (p.anchor().isEmpty()) return Math.abs(p.scrollY() - q.scrollY()) <= SAME_SPOT_PX; // no section: the absolute spot
        return Math.abs(p.sectionOffset() - q.sectionOffset()) <= SAME_SPOT_PX;
    }

    private static String newId(Set<String> taken) {
        String id;
        do {
            id = String.format("%08x", RANDOM.nextInt());
        } while (taken.contains(id));
        return id;
    }
}
