package fr.citizen.affiches.client;

import fr.citizen.affiches.block.AfficheBlockEntity;
import fr.citizen.affiches.network.ImageChunkPayload;
import fr.citizen.affiches.network.RequestImagePayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Point d'entrée client appelé depuis le code commun (jamais exécuté sur un serveur dédié). */
public final class ClientAccess {

    private ClientAccess() {}

    private static int sitePort = -1;
    private static String siteHost = "";
    private static List<String> siteImages = List.of();

    public static void openEditor(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        String current = "";
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof AfficheBlockEntity be) {
            current = be.getImage();
        }
        AfficheViewer.forceClose();
        mc.setScreen(new AfficheEditScreen(pos, current));
    }

    // ---------- Site des affiches ----------

    public static void requestSiteImage(String path) {
        if (Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(new RequestImagePayload(path));
        }
    }

    public static void onImageChunk(ImageChunkPayload p) {
        ImageCache.onSiteChunk(p.path(), p.index(), p.total(), p.data(), p.error());
    }

    public static void onSiteInfo(int port, String publicHost) {
        sitePort = port;
        siteHost = publicHost == null ? "" : publicHost;
        ImageCache.retrySiteImages();
    }

    public static void onSiteList(List<String> images) {
        siteImages = List.copyOf(images);
        if (Minecraft.getInstance().screen instanceof AfficheEditScreen screen) {
            screen.onSiteListReceived();
        }
    }

    public static List<String> siteImages() {
        return siteImages;
    }

    public static void reset() {
        sitePort = -1;
        siteHost = "";
        siteImages = List.of();
    }

    /** « http://hôte:30089 », ou null tant que le serveur n'a pas envoyé ses informations. */
    @Nullable
    public static String siteBaseUrl() {
        if (sitePort <= 0) return null;
        String host = siteHost;
        if (host.isEmpty()) {
            ServerData data = Minecraft.getInstance().getCurrentServer();
            host = data == null ? "127.0.0.1" : hostOnly(data.ip);
        }
        if (host.contains(":") && !host.startsWith("[")) host = "[" + host + "]"; // IPv6
        return "http://" + host + ":" + sitePort;
    }

    /** « play.citizen.fr:25565 » → « play.citizen.fr » ; gère aussi « [::1]:25565 ». */
    private static String hostOnly(String address) {
        String a = address.trim();
        if (a.startsWith("[")) {
            int end = a.indexOf(']');
            return end > 0 ? a.substring(1, end) : a;
        }
        int colon = a.indexOf(':');
        if (colon >= 0 && colon == a.lastIndexOf(':')) return a.substring(0, colon);
        return a.isEmpty() ? "127.0.0.1" : a;
    }
}
