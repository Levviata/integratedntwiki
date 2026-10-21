package com.levviata.integratedntwiki.client.jei;

import java.util.Optional;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.constants.*;

/** Reads the ingredient JEI is hovering. Only touch this class when JEI is loaded. */
public final class JeiHover {
    static volatile IJeiRuntime runtime;

    private JeiHover() {}

    /** The hovered ItemStack or FluidStack (as Object), from the ingredient list, bookmarks or recipe screen. */
    public static Optional<Object> hovered() {
        IJeiRuntime jei = runtime;
        if (jei == null) return Optional.empty();
        return first(jei.getIngredientListOverlay().getIngredientUnderMouse())
                .or(() -> first(jei.getBookmarkOverlay().getIngredientUnderMouse()))
                .or(() -> Optional.of(jei.getRecipesGui().getIngredientUnderMouse(VanillaTypes.ITEM_STACK)));
    }

    /** True while the player types in JEI's search bar (so H must not open the wiki). */
    public static boolean typing() {
        IJeiRuntime jei = runtime;
        return jei != null && jei.getIngredientListOverlay().hasKeyboardFocus();
    }

    private static Optional<Object> first(Optional<ITypedIngredient<?>> ingredient) {
        return ingredient.map(ITypedIngredient::getIngredient);
    }
}
