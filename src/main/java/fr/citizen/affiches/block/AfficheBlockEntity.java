package fr.citizen.affiches.block;

import fr.citizen.affiches.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class AfficheBlockEntity extends BlockEntity {

    private static final String TAG_IMAGE = "image";
    private static final String TAG_OWNER = "proprietaire";

    private String image = "";
    /** Joueur qui a posé l'affiche (null pour les affiches posées avant la 1.2). */
    @Nullable private UUID owner;

    public AfficheBlockEntity(BlockPos pos, BlockState state) {
        this(ModRegistry.AFFICHE_BE.get(), pos, state);
    }

    protected AfficheBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public String getImage() {
        return image;
    }

    public boolean hasImage() {
        return !image.isEmpty();
    }

    public void setImage(String newImage) {
        this.image = newImage == null ? "" : newImage;
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    @Nullable
    public UUID getOwner() {
        return owner;
    }

    public void setOwner(@Nullable UUID owner) {
        this.owner = owner;
        setChanged();
    }

    // ---------- Sauvegarde ----------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!image.isEmpty()) tag.putString(TAG_IMAGE, image);
        if (owner != null) tag.putUUID(TAG_OWNER, owner);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        image = tag.getString(TAG_IMAGE);
        owner = tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
    }

    // ---------- Synchronisation client ----------

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_IMAGE, image); // toujours envoyé, même vide, pour effacer côté client
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---------- Composants d'objet (pose / casse / pick-block) ----------

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        image = input.getOrDefault(ModRegistry.IMAGE.get(), "");
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!image.isEmpty()) builder.set(ModRegistry.IMAGE.get(), image);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(TAG_IMAGE);
    }
}
