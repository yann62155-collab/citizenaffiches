package fr.citizen.affiches.block;

import com.mojang.serialization.MapCodec;
import fr.citizen.affiches.AfficheConfig;
import fr.citizen.affiches.client.ClientAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Affiche murale fine (1/16 de bloc), collée sur la face d'un bloc.
 * FACING = direction vers laquelle l'affiche est tournée (opposée au mur).
 */
public class AfficheBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final MapCodec<AfficheBlock> CODEC = simpleCodec(AfficheBlock::new);

    private static final VoxelShape SHAPE_NORTH = Block.box(1, 1, 15, 15, 15, 16);
    private static final VoxelShape SHAPE_SOUTH = Block.box(1, 1, 0, 15, 15, 1);
    private static final VoxelShape SHAPE_WEST  = Block.box(15, 1, 1, 16, 15, 15);
    private static final VoxelShape SHAPE_EAST  = Block.box(0, 1, 1, 1, 15, 15);

    public AfficheBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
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

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        if (face.getAxis().isVertical()) return null; // uniquement sur un mur
        BlockState state = defaultBlockState().setValue(FACING, face);
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos support = pos.relative(facing.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level, support, facing);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    /** Clic droit main vide : les opérateurs choisissent l'image. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            // Le client ne connaît pas la config serveur : il ouvre l'éditeur pour les opérateurs
            // (niveau 2+). Le serveur revérifie de toute façon avant d'appliquer.
            if (player.hasPermissions(2)) {
                ClientAccess.openEditor(pos);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }
        return player.hasPermissions(AfficheConfig.NIVEAU_PERMISSION.get())
                ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    /** Retient qui a posé l'affiche : ce joueur pourra y mettre ses propres images. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof Player player
                && level.getBlockEntity(pos) instanceof AfficheBlockEntity be) {
            be.setOwner(player.getUUID());
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AfficheBlockEntity(pos, state);
    }
}
