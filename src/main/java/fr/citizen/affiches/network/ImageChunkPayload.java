package fr.citizen.affiches.network;

import fr.citizen.affiches.CitizenAffiches;
import fr.citizen.affiches.client.ClientAccess;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Serveur → client : un morceau d'image du site (ou une erreur si total == 0). */
public record ImageChunkPayload(String path, int index, int total, byte[] data, String error)
        implements CustomPacketPayload {

    public static final Type<ImageChunkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CitizenAffiches.MODID, "image_chunk"));

    public static final StreamCodec<ByteBuf, ImageChunkPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), ImageChunkPayload::path,
            ByteBufCodecs.VAR_INT, ImageChunkPayload::index,
            ByteBufCodecs.VAR_INT, ImageChunkPayload::total,
            ByteBufCodecs.byteArray(RequestImagePayload.CHUNK), ImageChunkPayload::data,
            ByteBufCodecs.stringUtf8(256), ImageChunkPayload::error,
            ImageChunkPayload::new);

    public static ImageChunkPayload error(String path, String message) {
        return new ImageChunkPayload(path, 0, 0, new byte[0], message);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnClient(ImageChunkPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientAccess.onImageChunk(payload));
    }
}
