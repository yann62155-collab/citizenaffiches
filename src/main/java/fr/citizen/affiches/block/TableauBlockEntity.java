package fr.citizen.affiches.block;

import fr.citizen.affiches.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Une case du tableau : au plus une affiche. Le propriétaire hérité est le joueur qui l'a accrochée. */
public class TableauBlockEntity extends AfficheBlockEntity {

    private static final String TAG_BOARD_OWNER = "proprietaire_tableau";

    /** Joueur qui a posé le tableau : il peut décrocher toutes les affiches. */
    @Nullable private UUID boardOwner;

    public TableauBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistry.TABLEAU_BE.get(), pos, state);
    }

    public void setBoardOwner(@Nullable UUID boardOwner) {
        this.boardOwner = boardOwner;
        setChanged();
    }

    public boolean canTake(UUID player) {
        return player.equals(getOwner()) || player.equals(boardOwner);
    }

    public ItemStack toStack() {
        ItemStack stack = new ItemStack(ModRegistry.AFFICHE_ITEM.get());
        stack.set(ModRegistry.IMAGE.get(), getImage());
        return stack;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (boardOwner != null) tag.putUUID(TAG_BOARD_OWNER, boardOwner);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        boardOwner = tag.hasUUID(TAG_BOARD_OWNER) ? tag.getUUID(TAG_BOARD_OWNER) : null;
    }
}
