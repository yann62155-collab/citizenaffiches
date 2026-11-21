package fr.citizen.affiches.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import fr.citizen.affiches.AfficheImages;
import fr.citizen.affiches.CitizenAffiches;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cache client des images d'affiches : textures du mod / pack de ressources,
 * ou images web téléchargées une seule fois par session.
 */
public final class ImageCache {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_BYTES = 6 * 1024 * 1024;
    private static final int MAX_SIDE = 4096;

    public enum Status { LOADING, READY, FAILED }

    public record Entry(Status status, @Nullable ResourceLocation texture, int width, int height, String error) {
        static final Entry LOADING = new Entry(Status.LOADING, null, 0, 0, "");
        static final Entry FAILED = new Entry(Status.FAILED, null, 0, 0, "");
        static Entry failed(String why) { return new Entry(Status.FAILED, null, 0, 0, why == null ? "" : why); }
        Entry(Status status, @Nullable ResourceLocation texture, int width, int height) {
            this(status, texture, width, height, "");
        }
        public boolean ready() { return status == Status.READY; }
    }

    /** Morceaux reçus pour les images du site, en attendant d'avoir l'image complète. */
    private static final Map<String, byte[][]> PARTS = new ConcurrentHashMap<>();

    private static final Map<String, Entry> CACHE = new ConcurrentHashMap<>();
    private static HttpClient http;

    private ImageCache() {}

    /** Retourne l'état de l'image ; lance le chargement au premier appel. */
    public static Entry get(String key) {
        if (key == null || key.isEmpty()) return Entry.FAILED;
        Entry e = CACHE.get(key);
        if (e != null) return e;
        if (AfficheImages.isSite(key)) {
            // Image du site : demandée au serveur par la connexion Minecraft (pas besoin du port du site).
            if (Minecraft.getInstance().getConnection() == null) return Entry.LOADING;
            CACHE.put(key, Entry.LOADING);
            ClientAccess.requestSiteImage(AfficheImages.sitePath(key));
            return CACHE.get(key);
        }
        CACHE.put(key, Entry.LOADING);
        if (AfficheImages.isUrl(key)) {
            downloadAsync(key, key);
        } else {
            CACHE.put(key, loadResource(key));
        }
        return CACHE.get(key);
    }

    /** À appeler après un rechargement des ressources (F3+T) pour relire les tailles. */
    public static void clearResources() {
        CACHE.entrySet().removeIf(en -> !AfficheImages.isUrl(en.getKey()) && !AfficheImages.isSite(en.getKey()));
    }

    /** Les images « site: » en échec sont retentées (ex. infos du serveur reçues). */
    public static void retrySiteImages() {
        CACHE.entrySet().removeIf(en -> AfficheImages.isSite(en.getKey()) && !en.getValue().ready());
    }

    /** Oublie toutes les images téléchargées (déconnexion) : les affiches modifiées seront relues. */
    public static void clearDownloaded() {
        Minecraft mc = Minecraft.getInstance();
        PARTS.clear();
        CACHE.entrySet().removeIf(en -> {
            String k = en.getKey();
            if (!AfficheImages.isUrl(k) && !AfficheImages.isSite(k)) return false;
            if (en.getValue().texture() != null) mc.getTextureManager().release(en.getValue().texture());
            return true;
        });
    }

    private static Entry loadResource(String key) {
        ResourceLocation tex = AfficheImages.textureOf(key);
        if (tex == null) return Entry.FAILED;
        Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(tex);
        if (res.isEmpty()) {
            LOGGER.warn("[Affiches] Texture introuvable : {}", tex);
            return Entry.FAILED;
        }
        try (InputStream in = res.get().open(); NativeImage img = NativeImage.read(in)) {
            return new Entry(Status.READY, tex, img.getWidth(), img.getHeight());
        } catch (Exception ex) {
            LOGGER.warn("[Affiches] Lecture impossible de {} : {}", tex, ex.toString());
            return Entry.FAILED;
        }
    }

    private static synchronized HttpClient http() {
        if (http == null) {
            http = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();
        }
        return http;
    }

    private static void downloadAsync(String cacheKey, String url) {
        CompletableFuture.supplyAsync(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(20))
                        .header("User-Agent", "CitizenAffiches/1.0 (Minecraft)")
                        .GET().build();
                HttpResponse<byte[]> resp = http().send(req, HttpResponse.BodyHandlers.ofByteArray());
                if (resp.statusCode() / 100 != 2) throw new IllegalStateException("HTTP " + resp.statusCode());
                byte[] body = resp.body();
                if (body.length > MAX_BYTES) throw new IllegalStateException("image trop lourde");
                NativeImage img = NativeImage.read(new ByteArrayInputStream(toPng(body)));
                if (img.getWidth() > MAX_SIDE || img.getHeight() > MAX_SIDE) {
                    img.close();
                    throw new IllegalStateException("image trop grande");
                }
                return img;
            } catch (Exception ex) {
                LOGGER.warn("[Affiches] Téléchargement impossible de {} : {}", url, ex.toString());
                String why = ex.getMessage() == null || ex.getMessage().isBlank() ? ex.getClass().getSimpleName() : ex.getMessage();
                Minecraft.getInstance().execute(() -> {
                    if (CACHE.get(cacheKey) == Entry.LOADING) CACHE.put(cacheKey, Entry.failed("Téléchargement impossible (" + why + ")"));
                });
                return null;
            }
        }, Util.backgroundExecutor()).thenAccept(img -> Minecraft.getInstance().execute(() -> {
            if (img == null) {
                if (CACHE.get(cacheKey) == Entry.LOADING) CACHE.put(cacheKey, Entry.failed("Téléchargement impossible"));
                return;
            }
            if (CACHE.get(cacheKey) != Entry.LOADING) { // cache vidé entre-temps
                img.close();
                return;
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(CitizenAffiches.MODID,
                    "web/" + UUID.nameUUIDFromBytes(cacheKey.getBytes()).toString());
            int w = img.getWidth(), h = img.getHeight();
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
            CACHE.put(cacheKey, new Entry(Status.READY, id, w, h));
        }));
    }

    // ------------------------------------------------------------------ images du site (par le jeu)

    /** Reçoit un morceau envoyé par le serveur ; décode l'image quand tous les morceaux sont là. */
    public static void onSiteChunk(String path, int index, int total, byte[] data, String error) {
        String key = AfficheImages.SITE_PREFIX + path;
        if (CACHE.get(key) != Entry.LOADING) return; // pas demandée, ou déjà traitée
        if (total <= 0) {
            PARTS.remove(key);
            CACHE.put(key, Entry.failed(error.isEmpty() ? "Image introuvable sur le serveur" : error));
            return;
        }
        if (total > 64 || index < 0 || index >= total) return;
        byte[][] parts = PARTS.computeIfAbsent(key, k -> new byte[total][]);
        if (parts.length != total) return;
        parts[index] = data;
        for (byte[] p : parts) if (p == null) return; // il en manque encore
        PARTS.remove(key);

        ByteArrayOutputStream all = new ByteArrayOutputStream();
        for (byte[] p : parts) all.writeBytes(p);
        byte[] bytes = all.toByteArray();
        CompletableFuture.supplyAsync(() -> {
            try {
                NativeImage img = NativeImage.read(new ByteArrayInputStream(toPng(bytes)));
                if (img.getWidth() > MAX_SIDE || img.getHeight() > MAX_SIDE) {
                    img.close();
                    return null;
                }
                return img;
            } catch (Exception ex) {
                LOGGER.warn("[Affiches] Image {} illisible : {}", path, ex.toString());
                return null;
            }
        }, Util.backgroundExecutor()).thenAccept(img -> Minecraft.getInstance().execute(() -> {
            if (CACHE.get(key) != Entry.LOADING) {
                if (img != null) img.close();
                return;
            }
            if (img == null) {
                CACHE.put(key, Entry.failed("Image illisible"));
                return;
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(CitizenAffiches.MODID,
                    "web/" + UUID.nameUUIDFromBytes(key.getBytes()).toString());
            int w = img.getWidth(), h = img.getHeight();
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
            CACHE.put(key, new Entry(Status.READY, id, w, h));
        }));
    }

    /** Convertit JPG/GIF/BMP en PNG (NativeImage ne lit que le PNG). */
    private static byte[] toPng(byte[] data) {
        if (data.length > 8 && (data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') {
            return data;
        }
        try {
            BufferedImage bi = ImageIO.read(new ByteArrayInputStream(data));
            if (bi == null) return data;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(bi, "png", out);
            return out.toByteArray();
        } catch (Throwable t) {
            return data;
        }
    }
}
