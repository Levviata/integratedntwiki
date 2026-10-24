package com.levviata.integratedntwiki.client.jei;

import java.util.Optional;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Fabric 1.20.1 variant of the JEI hover reader. Same behaviour as the shared one, except that a platform fluid ingredient
 * (JEI's Fabric type) is handed on as the {@link FluidStack} stand-in the shared {@code WikiTargets} understands. The fluid is
 * found through JEI's own ingredient helper (registry id of the ingredient), not through a Fabric-specific accessor.
 * Only touch this class when JEI is loaded.
 */
public final class JeiHover {
    static volatile IJeiRuntime runtime;

    private JeiHover() {}

    /** The hovered ItemStack or FluidStack (as Object), from the ingredient list, bookmarks or recipe screen. */
    public static Optional<Object> hovered() {
        IJeiRuntime jei = runtime;
        if (jei == null) return Optional.empty();
        return first(jei, jei.getIngredientListOverlay().getIngredientUnderMouse())
                .or(() -> first(jei, jei.getBookmarkOverlay().getIngredientUnderMouse()))
                .or(() -> inRecipes(jei));
    }

    /** The recipe screen can only be asked per ingredient type: ItemStack and the platform fluid type. */
    private static Optional<Object> inRecipes(IJeiRuntime jei) {
        IRecipesGui gui = jei.getRecipesGui();
        return underMouse(jei, gui, VanillaTypes.ITEM_STACK)
                .or(() -> underMouse(jei, gui, jei.getJeiHelpers().getPlatformFluidHelper().getFluidIngredientType()));
    }

    private static <T> Optional<Object> underMouse(IJeiRuntime jei, IRecipesGui gui, IIngredientType<T> type) {
        return gui.getIngredientUnderMouse(type).map(i -> convert(jei, type, i));
    }

    /** True while the player types in JEI's search bar (so H must not open the wiki). */
    public static boolean typing() {
        IJeiRuntime jei = runtime;
        return jei != null && jei.getIngredientListOverlay().hasKeyboardFocus();
    }

    private static Optional<Object> first(IJeiRuntime jei, Optional<ITypedIngredient<?>> ingredient) {
        return ingredient.map(typed -> convertTyped(jei, typed));
    }

    private static <T> Object convertTyped(IJeiRuntime jei, ITypedIngredient<T> typed) {
        return convert(jei, typed.getType(), typed.getIngredient());
    }

    private static <T> Object convert(IJeiRuntime jei, IIngredientType<T> type, T ingredient) {
        if (ingredient instanceof ItemStack) return ingredient;
        ResourceLocation id = jei.getIngredientManager().getIngredientHelper(type).getResourceLocation(ingredient);
        return new FluidStack(BuiltInRegistries.FLUID.get(id)); // unknown ids give Fluids.EMPTY, which WikiTargets ignores
    }
}
