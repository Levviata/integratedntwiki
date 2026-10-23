package com.levviata.integratedntwiki.config;

import com.levviata.integratedntwiki.IntegratedNTWiki;
import com.levviata.integratedntwiki.shell.MarkerStore;
import java.util.ArrayList;
import java.util.List;

/**
 * Where markers live between sessions: the mod's own client config ({@link WikiConfig#MARKERS}), written with the same
 * {@code set} + {@code save} the shell scale already uses. Nothing about markers is kept in GUI or tab state, so closing
 * the browser, closing the game or closing the tab that made a marker cannot lose one.
 */
public final class MarkerStorage {
    private static MarkerStore store;

    private MarkerStorage() {}

    /** The one store. Lazily created; it reads the config on first use (and again each time the marker panel opens). */
    public static MarkerStore get() {
        if (store == null) store = new MarkerStore(new ConfigBackend());
        return store;
    }

    private static final class ConfigBackend implements MarkerStore.Backend {
        @Override
        public List<String> load() {
            // get() throws IllegalStateException before the config has loaded: the store treats that as "unavailable" and never writes
            return new ArrayList<>(WikiConfig.MARKERS.get());
        }

        @Override
        public void save(List<String> lines) {
            try {
                WikiConfig.MARKERS.set(new ArrayList<>(lines));
                WikiConfig.MARKERS.save();
            } catch (RuntimeException e) {
                IntegratedNTWiki.LOGGER.warn("Could not save the markers to the config", e);
                throw e;
            }
        }
    }
}
