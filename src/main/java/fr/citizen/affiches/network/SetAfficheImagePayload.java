package fr.citizen.affiches.network;

import fr.citizen.affiches.AfficheImages;
import fr.citizen.affiches.CitizenAffiches;
import fr.citizen.affiches.command.AfficheCommand;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client → serveur : un opérateur choisit l'image d'une affiche depuis l'éditeur. */
public record SetAfficheImagePayload(BlockPos pos, String image) implements CustomPacketPayload {

    public static final Type<SetAfficheImagePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CitizenAffiches.MODID, "set_image"));

    public static final StreamCodec<ByteBuf, SetAfficheImagePayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SetAfficheImagePayload::pos,
            ByteBufCodecs.stringUtf8(AfficheImages.MAX_KEY_LENGTH), SetAfficheImagePayload::image,
            SetAfficheImagePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnServer(SetAfficheImagePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            // Anti-triche : il faut être à portée de l'affiche.
            if (player.distanceToSqr(payload.pos().getCenter()) > 10 * 10) return;
            AfficheCommand.applyImage(player, payload.pos(), payload.image());
        });
    }
}
