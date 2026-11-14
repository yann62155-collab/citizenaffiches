package fr.citizen.affiches.item;

import fr.citizen.affiches.AfficheImages;
import fr.citizen.affiches.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;

public class AfficheItem extends BlockItem {

    public AfficheItem(Block block, Properties properties) {
        super(block, properties);
    }

    public static String getImage(ItemStack stack) {
        String img = stack.get(ModRegistry.IMAGE.get());
        return img == null ? "" : img;
    }

    public static boolean isPrinted(ItemStack stack) {
        return !getImage(stack).isEmpty();
    }

    @Override
    public Component getName(ItemStack stack) {
        return isPrinted(stack)
                ? Component.translatable("item.citizenaffiches.affiche_imprimee")
                : Component.translatable("item.citizenaffiches.affiche_vierge");
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String img = getImage(stack);
        if (img.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.citizenaffiches.vierge").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.literal("« " + AfficheImages.displayName(img) + " »")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
            if (flag.isAdvanced()) {
                tooltip.add(Component.literal(img).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }
}
