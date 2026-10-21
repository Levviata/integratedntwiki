package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.config.WikiConfig;
import java.util.ArrayList;
import java.util.List;

/** Something the player wants a wiki article for: registry id plus display name. */
public record WikiTarget(String id, String name) {
    /** Names to search, in order: display name first, then the configured mapped article. */
    public List<String> candidates() {
        List<String> names = new ArrayList<>(List.of(name));
        String mapped = WikiConfig.mappedArticle(id, name);
        if (mapped != null && !mapped.equalsIgnoreCase(name)) names.add(mapped);
        return names;
    }

    /** NTM objects are always searchable; anything else only when the player mapped it. */
    boolean searchable() {
        return id.startsWith("hbm:") || WikiConfig.mappedArticle(id, name) != null;
    }
}
