package fr.citizen.affiches.network;

import fr.citizen.affiches.CitizenAffiches;
import fr.citizen.affiches.client.ClientAccess;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** Serveur → client : images disponibles sur le site (« dossier/image.png »), pour l'éditeur. */
public record SiteListPayload(List<String> images) implements CustomPacketPayload {

    public static final Type<SiteListPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CitizenAffiches.MODID, "site_list"));

    public static final StreamCodec<ByteBuf, SiteListPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256).apply(ByteBufCodecs.list(4000)), SiteListPayload::images,
            SiteListPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnClient(SiteListPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientAccess.onSiteList(payload.images()));
    }
}
