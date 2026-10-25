package com.levviata.integratedntwiki.shell;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * The key + modifier chords the player set from the browser's Controls menu, for the loaders whose own key mapping cannot hold a
 * modifier (Fabric, Forge 1.7.10): the game stores the key, this file stores the modifier that goes with it. Keys and modifiers are
 * GLFW numbers (modifier bits: Shift 1, Ctrl 2, Alt 4). A saved chord only counts while the game's key is still the key it was saved
 * with, so rebinding in the game's own Key Binds screen (which sets a key and no modifier) simply wins. Pure: no Minecraft types.
 */
public final class KeyChordStore {
    /** One saved chord. */
    public record Chord(int key, int mods) {}

    private final Path file;
    private final Map<String, Chord> saved = new HashMap<>();

    public KeyChordStore(Path file) {
        this.file = file;
        load();
    }

    private void load() {
        if (!Files.exists(file)) return;
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file)) {
            p.load(in);
        } catch (IOException | RuntimeException e) {
            return; // an unreadable file is the same as no saved chords
        }
        for (String name : p.stringPropertyNames()) {
            String[] f = p.getProperty(name, "").split(",");
            if (f.length != 2) continue;
            try {
                saved.put(name, new Chord(Integer.parseInt(f[0].trim()), Integer.parseInt(f[1].trim())));
            } catch (NumberFormatException ignored) {
                // a hand-edited bad line is skipped
            }
        }
    }

    /** Remembers {@code name} on {@code key} with {@code mods} and writes the file. */
    public synchronized void set(String name, int key, int mods) {
        saved.put(name, new Chord(key, mods & 7));
        Properties p = new Properties();
        for (Map.Entry<String, Chord> e : saved.entrySet()) p.setProperty(e.getKey(), e.getValue().key() + "," + e.getValue().mods());
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            try (Writer out = Files.newBufferedWriter(file)) {
                p.store(out, "IntegratedNTWiki key chords (key,modifiers; GLFW numbers). Written by the Controls menu.");
            }
        } catch (IOException ignored) {
            // the chord still works until the game closes
        }
    }

    /**
     * The modifier bits in force for a mapping now.
     *
     * @param currentKey  the key the game has the mapping on (GLFW), -1 when unbound
     * @param defaultKey  the mapping's default key
     * @param defaultMods the mapping's default modifier bits (kept only while the key is still the default one)
     */
    public synchronized int mods(String name, int currentKey, int defaultKey, int defaultMods) {
        Chord c = saved.get(name);
        if (c != null && c.key() == currentKey) return c.mods();
        return currentKey == defaultKey ? defaultMods : 0;
    }
}
