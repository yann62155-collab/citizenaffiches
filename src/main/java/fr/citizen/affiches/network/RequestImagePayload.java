package fr.citizen.affiches.network;

import fr.citizen.affiches.AfficheImages;
import fr.citizen.affiches.CitizenAffiches;
import fr.citizen.affiches.web.ImageStore;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client → serveur : « envoie-moi l'image site:dossier/image.png ».
 * L'image passe par la connexion Minecraft : les joueurs n'ont pas besoin d'accéder au port du site.
 */
public record RequestImagePayload(String path) implements CustomPacketPayload {

    /** Morceaux de 512 Ko : sous la limite de 1 Mo d'un paquet Minecraft. */
    public static final int CHUNK = 512 * 1024;
    private static final int MAX_FILE = 16 * 1024 * 1024;
    /** Anti-spam : même image demandée au plus une fois toutes les 2 s par joueur. */
    private static final Map<UUID, Map<String, Long>> RECENT = new ConcurrentHashMap<>();

    public static final Type<RequestImagePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CitizenAffiches.MODID, "request_image"));

    public static final StreamCodec<ByteBuf, RequestImagePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), RequestImagePayload::path,
            RequestImagePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnServer(RequestImagePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            String path = payload.path();
            if (!AfficheImages.isValidSitePath(path)) {
                PacketDistributor.sendToPlayer(player, ImageChunkPayload.error(path, "Nom d'image invalide."));
                return;
            }
            long now = System.currentTimeMillis();
            Map<String, Long> mine = RECENT.computeIfAbsent(player.getUUID(), k -> new ConcurrentHashMap<>());
            mine.values().removeIf(t -> now - t > 2000);
            if (mine.putIfAbsent(path, now) != null) return;

            Path file = ImageStore.resolve(path);
            byte[] data;
            try {
                if (file == null || !Files.isRegularFile(file)) {
                    PacketDistributor.sendToPlayer(player, ImageChunkPayload.error(path,
                            "Cette image n'existe pas sur le serveur (supprimée ?)."));
                    return;
                }
                if (Files.size(file) > MAX_FILE) {
                    PacketDistributor.sendToPlayer(player, ImageChunkPayload.error(path, "Image trop lourde."));
                    return;
                }
                data = Files.readAllBytes(file);
            } catch (Exception e) {
                PacketDistributor.sendToPlayer(player, ImageChunkPayload.error(path, "Lecture impossible sur le serveur."));
                return;
            }
            int total = Math.max(1, (data.length + CHUNK - 1) / CHUNK);
            for (int i = 0; i < total; i++) {
                byte[] part = Arrays.copyOfRange(data, i * CHUNK, Math.min(data.length, (i + 1) * CHUNK));
                PacketDistributor.sendToPlayer(player, new ImageChunkPayload(path, i, total, part, ""));
            }
        });
    }

    public static void forget(UUID player) {
        RECENT.remove(player);
    }
}
