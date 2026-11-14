package fr.citizen.affiches.network;

import fr.citizen.affiches.CitizenAffiches;
import fr.citizen.affiches.client.ClientAccess;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Serveur → client, à la connexion : où télécharger les images « site: ». */
public record SiteInfoPayload(int port, String publicHost) implements CustomPacketPayload {

    public static final Type<SiteInfoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CitizenAffiches.MODID, "site_info"));

    public static final StreamCodec<ByteBuf, SiteInfoPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SiteInfoPayload::port,
            ByteBufCodecs.stringUtf8(255), SiteInfoPayload::publicHost,
            SiteInfoPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnClient(SiteInfoPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientAccess.onSiteInfo(payload.port(), payload.publicHost()));
    }
}
