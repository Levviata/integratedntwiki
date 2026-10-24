package com.levviata.integratedntwiki.client.jei;

import java.util.Optional;
import mezz.jei.api.IJeiRuntime;

/** Reads the ingredient JEI is hovering (JEI 4.x on Cleanroom 1.12.2). Only touch this class when JEI is loaded. */
public final class JeiHover {
    static volatile IJeiRuntime runtime;

    private JeiHover() {}

    /** The hovered ItemStack or FluidStack (as Object), from the ingredient list, bookmarks or recipe screen. */
    public static Optional<Object> hovered() {
        IJeiRuntime jei = runtime;
        if (jei == null) return Optional.empty();
        return Optional.ofNullable(jei.getIngredientListOverlay().getIngredientUnderMouse())
                .or(() -> Optional.ofNullable(jei.getBookmarkOverlay().getIngredientUnderMouse()))
                .or(() -> Optional.ofNullable(jei.getRecipesGui().getIngredientUnderMouse()));
    }

    /** True while the player types in JEI's search bar (so H must not open the wiki). */
    public static boolean typing() {
        IJeiRuntime jei = runtime;
        return jei != null && jei.getIngredientListOverlay().hasKeyboardFocus();
    }
}
