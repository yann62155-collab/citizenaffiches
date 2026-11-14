package fr.citizen.affiches.recipe;

import fr.citizen.affiches.ModRegistry;
import fr.citizen.affiches.item.AfficheItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Recopie d'affiche : 1 affiche imprimée + 1 encre (colorant noir ou poche d'encre)
 * + 1 à 7 affiches vierges → autant d'affiches imprimées. L'originale est rendue.
 */
public class CopieAfficheRecipe extends CustomRecipe {

    public CopieAfficheRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static boolean isInk(ItemStack stack) {
        return stack.is(Items.BLACK_DYE) || stack.is(Items.INK_SAC);
    }

    private static boolean isAffiche(ItemStack stack) {
        return stack.is(ModRegistry.AFFICHE_ITEM.get());
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        int printed = 0, blank = 0, ink = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (isAffiche(stack)) {
                if (AfficheItem.isPrinted(stack)) printed++; else blank++;
            } else if (isInk(stack)) {
                ink++;
            } else {
                return false;
            }
        }
        return printed == 1 && ink == 1 && blank >= 1;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        String image = "";
        int blank = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (!isAffiche(stack)) continue;
            if (AfficheItem.isPrinted(stack)) image = AfficheItem.getImage(stack); else blank++;
        }
        if (image.isEmpty() || blank == 0) return ItemStack.EMPTY;
        ItemStack result = new ItemStack(ModRegistry.AFFICHE_ITEM.get(), blank);
        result.set(ModRegistry.IMAGE.get(), image);
        return result;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (isAffiche(stack) && AfficheItem.isPrinted(stack)) {
                remaining.set(i, stack.copyWithCount(1)); // on garde l'originale
            } else if (stack.hasCraftingRemainingItem()) {
                remaining.set(i, stack.getCraftingRemainingItem());
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRegistry.COPIE_AFFICHE.get();
    }
}
