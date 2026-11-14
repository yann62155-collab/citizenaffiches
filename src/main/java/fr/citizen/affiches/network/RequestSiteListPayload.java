package fr.citizen.affiches.network;

import fr.citizen.affiches.AfficheConfig;
import fr.citizen.affiches.CitizenAffiches;
import fr.citizen.affiches.web.ImageStore;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** Client → serveur : l'éditeur d'affiche demande la liste des images du site. */
public record RequestSiteListPayload() implements CustomPacketPayload {

    public static final RequestSiteListPayload INSTANCE = new RequestSiteListPayload();

    public static final Type<RequestSiteListPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CitizenAffiches.MODID, "request_site_list"));

    public static final StreamCodec<ByteBuf, RequestSiteListPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnServer(RequestSiteListPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!player.hasPermissions(AfficheConfig.NIVEAU_PERMISSION.get())) return;
            List<String> all = ImageStore.listAll();
            if (all.size() > 4000) all = all.subList(0, 4000);
            PacketDistributor.sendToPlayer(player, new SiteListPayload(List.copyOf(all)));
        });
    }
}
