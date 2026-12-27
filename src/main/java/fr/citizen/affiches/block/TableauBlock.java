package fr.citizen.affiches.block;

import com.mojang.serialization.MapCodec;
import fr.citizen.affiches.AfficheConfig;
import fr.citizen.affiches.ModRegistry;
import fr.citizen.affiches.client.ClientAccess;
import fr.citizen.affiches.item.AfficheItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Tableau d'affichage de 4 × 3 blocs : chaque bloc est une case qui reçoit une affiche (12 au total).
 * COL va de gauche à droite pour le joueur qui regarde le tableau, ROW de bas en haut.
 */
public class TableauBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final MapCodec<TableauBlock> CODEC = simpleCodec(TableauBlock::new);

    public static final int COLS = 4;
    public static final int ROWS = 3;
    public static final IntegerProperty COL = IntegerProperty.create("col", 0, COLS - 1);
    public static final IntegerProperty ROW = IntegerProperty.create("row", 0, ROWS - 1);

    /** Case posée sur le bloc cliqué, par ordre de préférence (selon la place à gauche et à droite). */
    private static final int[] ANCHOR_COLS = {1, 2, 0, 3};

    private static final VoxelShape SHAPE_NORTH = Block.box(0, 0, 14, 16, 16, 16);
    private static final VoxelShape SHAPE_SOUTH = Block.box(0, 0, 0, 16, 16, 2);
    private static final VoxelShape SHAPE_WEST  = Block.box(14, 0, 0, 16, 16, 16);
    private static final VoxelShape SHAPE_EAST  = Block.box(0, 0, 0, 2, 16, 16);

    public TableauBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH).setValue(COL, 0).setValue(ROW, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, COL, ROW);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SHAPE_SOUTH;
            case WEST -> SHAPE_WEST;
            case EAST -> SHAPE_EAST;
            default -> SHAPE_NORTH;
        };
    }

    // ---------- Pose et casse ----------

    /** Position de la case (col, row) à partir de la case en bas à gauche. */
    private static BlockPos cell(BlockPos origin, Direction facing, int col, int row) {
        return origin.relative(facing.getCounterClockWise(), col).above(row);
    }

    private static BlockPos origin(BlockPos pos, Direction facing, int col, int row) {
        return pos.relative(facing.getClockWise(), col).below(row);
    }

    /** Le bloc cliqué devient une case du bas ; il faut 4 × 3 blocs libres. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        Direction facing = face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite();
        for (int col : ANCHOR_COLS) {
            if (hasRoom(context, origin(context.getClickedPos(), facing, col, 0), facing)) {
                return defaultBlockState().setValue(FACING, facing).setValue(COL, col).setValue(ROW, 0);
            }
        }
        Player player = context.getPlayer();
        if (player != null && context.getLevel().isClientSide) {
            player.displayClientMessage(Component.translatable("message.citizenaffiches.tableau_place")
                    .withStyle(ChatFormatting.RED), true);
        }
        return null;
    }

    private static boolean hasRoom(BlockPlaceContext context, BlockPos origin, Direction facing) {
        Level level = context.getLevel();
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                BlockPos p = cell(origin, facing, col, row);
                if (level.isOutsideBuildHeight(p) || !level.getWorldBorder().isWithinBounds(p)
                        || !level.getBlockState(p).canBeReplaced(context)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;
        Direction facing = state.getValue(FACING);
        BlockPos origin = origin(pos, facing, state.getValue(COL), state.getValue(ROW));
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                BlockPos p = cell(origin, facing, col, row);
                if (!p.equals(pos)) {
                    level.setBlock(p, state.setValue(COL, col).setValue(ROW, row), Block.UPDATE_ALL);
                }
                if (placer instanceof Player player && level.getBlockEntity(p) instanceof TableauBlockEntity be) {
                    be.setBoardOwner(player.getUUID());
                }
            }
        }
    }

    /** Une case retirée fait tomber son affiche et retire le reste du tableau. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (state.is(newState.getBlock())) {
            super.onRemove(state, level, pos, newState, movedByPiston);
            return;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof TableauBlockEntity be && be.hasImage()) {
            Block.popResource(level, pos, be.toStack());
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (level.isClientSide) return;

        Direction facing = state.getValue(FACING);
        BlockPos origin = origin(pos, facing, state.getValue(COL), state.getValue(ROW));
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                BlockPos p = cell(origin, facing, col, row);
                BlockState expected = state.setValue(COL, col).setValue(ROW, row);
                if (!p.equals(pos) && level.getBlockState(p) == expected) {
                    level.removeBlock(p, false);
                }
            }
        }
    }

    // ---------- Accrocher / décrocher ----------

    /** Clic droit avec une affiche imprimée : elle est accrochée dans la case visée. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(ModRegistry.AFFICHE_ITEM.get())
                || !(level.getBlockEntity(pos) instanceof TableauBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;

        if (!AfficheItem.isPrinted(stack)) {
            refuse(player, "message.citizenaffiches.tableau_vierge");
        } else if (be.hasImage()) {
            refuse(player, "message.citizenaffiches.tableau_occupe");
        } else {
            be.setOwner(player.getUUID());
            be.setImage(AfficheItem.getImage(stack));
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1F, 1F);
        }
        return ItemInteractionResult.CONSUME;
    }

    /** Clic droit main vide : décroche l'affiche ; sur une case libre, les opérateurs ouvrent l'éditeur. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()
                || !(level.getBlockEntity(pos) instanceof TableauBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (!be.hasImage()) {
            if (!player.hasPermissions(2)) return InteractionResult.PASS;
            if (level.isClientSide) ClientAccess.openEditor(pos);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;

        if (!be.canTake(player.getUUID()) && !player.hasPermissions(AfficheConfig.NIVEAU_PERMISSION.get())) {
            refuse(player, "message.citizenaffiches.tableau_interdit");
            return InteractionResult.CONSUME;
        }
        ItemStack poster = be.toStack();
        be.setOwner(null);
        be.setImage("");
        player.getInventory().placeItemBackInInventory(poster);
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1F, 1F);
        return InteractionResult.CONSUME;
    }

    private static void refuse(Player player, String key) {
        player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TableauBlockEntity(pos, state);
    }
}
