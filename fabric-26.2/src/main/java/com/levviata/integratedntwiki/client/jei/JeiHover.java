package com.levviata.integratedntwiki.client.jei;

import java.util.Optional;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.fabric.ingredients.fluids.IJeiFluidIngredient;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.IRecipesGui;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Fabric variant of the JEI hover reader. Identical to the shared one except that JEI's Fabric fluid ingredient
 * ({@link IJeiFluidIngredient}) is handed on as the {@link FluidStack} the shared {@code WikiTargets} understands.
 * Only touch this class when JEI is loaded.
 */
public final class JeiHover {
    static volatile IJeiRuntime runtime;

    private JeiHover() {}

    /** The hovered ItemStack or FluidStack (as Object), from the ingredient list, bookmarks or recipe screen. */
    public static Optional<Object> hovered() {
        IJeiRuntime jei = runtime;
        if (jei == null) return Optional.empty();
        return first(jei.getIngredientListOverlay().getIngredientUnderMouse())
                .or(() -> first(jei.getBookmarkOverlay().getIngredientUnderMouse()))
                .or(() -> inRecipes(jei));
    }

    /** The recipe screen can only be asked per ingredient type: ItemStack and the platform fluid type. */
    private static Optional<Object> inRecipes(IJeiRuntime jei) {
        IRecipesGui gui = jei.getRecipesGui();
        return underMouse(gui, VanillaTypes.ITEM_STACK)
                .or(() -> underMouse(gui, jei.getJeiHelpers().getPlatformFluidHelper().getFluidIngredientType()));
    }

    private static <T> Optional<Object> underMouse(IRecipesGui gui, IIngredientType<T> type) {
        return gui.getIngredientUnderMouse(type).map(JeiHover::convert);
    }

    /** True while the player types in JEI's search bar (so H must not open the wiki). */
    public static boolean typing() {
        IJeiRuntime jei = runtime;
        return jei != null && jei.getIngredientListOverlay().hasKeyboardFocus();
    }

    private static Optional<Object> first(Optional<ITypedIngredient<?>> ingredient) {
        return ingredient.map(ITypedIngredient::getIngredient).map(JeiHover::convert);
    }

    private static Object convert(Object ingredient) {
        return ingredient instanceof IJeiFluidIngredient fluid ? new FluidStack(fluid.getFluidVariant().getFluid()) : ingredient;
    }
}
