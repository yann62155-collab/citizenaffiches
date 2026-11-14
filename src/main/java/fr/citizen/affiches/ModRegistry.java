package fr.citizen.affiches;

import com.mojang.serialization.Codec;
import fr.citizen.affiches.block.AfficheBlock;
import fr.citizen.affiches.block.AfficheBlockEntity;
import fr.citizen.affiches.item.AfficheItem;
import fr.citizen.affiches.recipe.CopieAfficheRecipe;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRegistry {

    private ModRegistry() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CitizenAffiches.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CitizenAffiches.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CitizenAffiches.MODID);
    public static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, CitizenAffiches.MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, CitizenAffiches.MODID);

    /** Clé de l'image imprimée sur une affiche (identifiant de texture ou URL). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> IMAGE =
            COMPONENTS.register("image", () -> DataComponentType.<String>builder()
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.stringUtf8(AfficheImages.MAX_KEY_LENGTH))
                    .build());

    public static final DeferredBlock<AfficheBlock> AFFICHE_BLOCK = BLOCKS.register("affiche",
            () -> new AfficheBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOL)
                    .noCollission()
                    .strength(0.5F)
                    .sound(SoundType.WOOL)
                    .ignitedByLava()
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredItem<AfficheItem> AFFICHE_ITEM = ITEMS.register("affiche",
            () -> new AfficheItem(AFFICHE_BLOCK.get(), new Item.Properties()));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AfficheBlockEntity>> AFFICHE_BE =
            BLOCK_ENTITIES.register("affiche",
                    () -> BlockEntityType.Builder.of(AfficheBlockEntity::new, AFFICHE_BLOCK.get()).build(null));

    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<CopieAfficheRecipe>> COPIE_AFFICHE =
            RECIPE_SERIALIZERS.register("copie_affiche",
                    () -> new SimpleCraftingRecipeSerializer<>(CopieAfficheRecipe::new));

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        COMPONENTS.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
    }
}
