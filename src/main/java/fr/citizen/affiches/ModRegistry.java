package fr.citizen.affiches;

import com.mojang.serialization.Codec;
import fr.citizen.affiches.block.AfficheBlock;
import fr.citizen.affiches.block.AfficheBlockEntity;
import fr.citizen.affiches.block.TableauBlock;
import fr.citizen.affiches.block.TableauBlockEntity;
import fr.citizen.affiches.item.AfficheItem;
import fr.citizen.affiches.recipe.CopieAfficheRecipe;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.BlockItem;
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

    /** Tableau d'affichage de 4 × 3 blocs (12 affiches). */
    public static final DeferredBlock<TableauBlock> TABLEAU_BLOCK = BLOCKS.register("tableau_affiches",
            () -> new TableauBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD)
                    .noOcclusion()
                    .ignitedByLava()
                    .pushReaction(PushReaction.BLOCK)));

    public static final DeferredItem<BlockItem> TABLEAU_ITEM = ITEMS.register("tableau_affiches",
            () -> new BlockItem(TABLEAU_BLOCK.get(), new Item.Properties().stacksTo(16)));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AfficheBlockEntity>> AFFICHE_BE =
            BLOCK_ENTITIES.register("affiche",
                    () -> BlockEntityType.Builder.of(AfficheBlockEntity::new, AFFICHE_BLOCK.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TableauBlockEntity>> TABLEAU_BE =
            BLOCK_ENTITIES.register("tableau_affiches",
                    () -> BlockEntityType.Builder.of(TableauBlockEntity::new, TABLEAU_BLOCK.get()).build(null));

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
