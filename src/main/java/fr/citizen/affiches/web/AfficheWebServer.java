package fr.citizen.affiches.web;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import fr.citizen.affiches.AfficheConfig;
import fr.citizen.affiches.AfficheImages;
import org.slf4j.Logger;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Site d'import des images des affiches (port 30089 par défaut).
 * <ul>
 *   <li>{@code /}            : connexion puis gestion (protégé)</li>
 *   <li>{@code /api/...}     : liste, dossiers, envoi, suppression (protégé)</li>
 *   <li>{@code /i/dossier/x} : images publiques, téléchargées par les jeux des joueurs</li>
 * </ul>
 */
public final class AfficheWebServer {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();
    private static final String COOKIE = "affiches_session";
    private static final long SESSION_MS = 12L * 3600_000L;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static HttpServer server;
    private static ExecutorService executor;
    private static final Map<String, Long> SESSIONS = new ConcurrentHashMap<>();
    /** Anti force brute : IP → [échecs, début de la fenêtre]. */
    private static final Map<String, long[]> FAILS = new ConcurrentHashMap<>();

    private AfficheWebServer() {}

    // ------------------------------------------------------------------ cycle de vie

    public static synchronized void start() {
        stop();
        if (!AfficheConfig.SITE_ACTIF.get()) return;
        int port = AfficheConfig.SITE_PORT.get();
        try {
            ImageStore.root();
            server = HttpServer.create(new InetSocketAddress(port), 0);
            server.createContext("/", AfficheWebServer::handle);
            executor = Executors.newFixedThreadPool(4, r -> {
                Thread t = new Thread(r, "CitizenAffiches-Web");
                t.setDaemon(true);
                return t;
            });
            server.setExecutor(executor);
            server.start();
            LOGGER.info("[Affiches] Site des affiches démarré sur le port {}", port);
        } catch (IOException e) {
            LOGGER.error("[Affiches] Impossible de démarrer le site sur le port {} : {}", port, e.toString());
            server = null;
        }
    }

    public static synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        SESSIONS.clear();
    }

    // ------------------------------------------------------------------ routage

    private static void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getRawPath();
            String method = ex.getRequestMethod();

            if (path.startsWith("/i/") && ("GET".equals(method) || "HEAD".equals(method))) {
                serveImage(ex, path.substring(3));
                return;
            }
            if (path.equals("/") && "GET".equals(method)) {
                servePage(ex, isLogged(ex) ? "index.html" : "login.html");
                return;
            }
            if (path.equals("/connexion") && "POST".equals(method)) {
                login(ex);
                return;
            }
            if (path.equals("/deconnexion")) {
                String token = sessionToken(ex);
                if (token != null) SESSIONS.remove(token);
                ex.getResponseHeaders().add("Set-Cookie", COOKIE + "=; Path=/; Max-Age=0");
                redirect(ex, "/");
                return;
            }
            if (path.startsWith("/api/")) {
                if (!isLogged(ex)) {
                    json(ex, 401, error("Session expirée, reconnectez-vous."));
                    return;
                }
                if (!"GET".equals(method) && ex.getRequestHeaders().getFirst("X-Affiches") == null) {
                    json(ex, 403, error("Requête refusée."));
                    return;
                }
                switch (path) {
                    case "/api/liste" -> apiList(ex);
                    case "/api/dossier" -> apiCreateFolder(ex);
                    case "/api/envoi" -> apiUpload(ex);
                    case "/api/supprimer" -> apiDelete(ex);
                    default -> json(ex, 404, error("Introuvable."));
                }
                return;
            }
            send(ex, 404, "text/plain; charset=utf-8", "Introuvable".getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            LOGGER.warn("[Affiches] Erreur du site : {}", e.toString());
            try {
                json(ex, 500, error("Erreur interne du serveur."));
            } catch (Exception ignored) {}
        } finally {
            ex.close();
        }
    }

    // ------------------------------------------------------------------ pages & images

    private static void servePage(HttpExchange ex, String name) throws IOException {
        try (InputStream in = AfficheWebServer.class.getResourceAsStream("/citizenaffiches_web/" + name)) {
            if (in == null) {
                send(ex, 500, "text/plain; charset=utf-8", "Page manquante".getBytes(StandardCharsets.UTF_8));
                return;
            }
            ex.getResponseHeaders().add("Cache-Control", "no-store");
            send(ex, 200, "text/html; charset=utf-8", in.readAllBytes());
        }
    }

    private static void serveImage(HttpExchange ex, String rawPath) throws IOException {
        String sitePath = URLDecoder.decode(rawPath, StandardCharsets.UTF_8);
        Path file = ImageStore.resolve(sitePath);
        if (file == null || !Files.isRegularFile(file)) {
            send(ex, 404, "text/plain; charset=utf-8", "Image introuvable".getBytes(StandardCharsets.UTF_8));
            return;
        }
        ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().add("Cache-Control", "no-cache");
        String type = sitePath.endsWith(".png") ? "image/png" : "image/jpeg";
        if ("HEAD".equals(ex.getRequestMethod())) {
            ex.getResponseHeaders().add("Content-Type", type);
            ex.sendResponseHeaders(200, -1);
            return;
        }
        send(ex, 200, type, Files.readAllBytes(file));
    }

    // ------------------------------------------------------------------ connexion

    private static void login(HttpExchange ex) throws IOException {
        String ip = ex.getRemoteAddress().getAddress().getHostAddress();
        long now = System.currentTimeMillis();
        long[] f = FAILS.computeIfAbsent(ip, k -> new long[]{0, now});
        if (now - f[1] > 10 * 60_000L) { f[0] = 0; f[1] = now; }
        if (f[0] >= 5) {
            redirect(ex, "/?erreur=bloque");
            return;
        }
        Map<String, String> form = parseForm(new String(readBody(ex, 8192), StandardCharsets.UTF_8));
        boolean ok = constantEquals(form.getOrDefault("identifiant", "").trim(), AfficheConfig.SITE_IDENTIFIANT.get())
                & constantEquals(form.getOrDefault("motdepasse", ""), AfficheConfig.SITE_MOT_DE_PASSE.get());
        if (!ok) {
            f[0]++;
            LOGGER.warn("[Affiches] Échec de connexion au site depuis {}", ip);
            redirect(ex, "/?erreur=1");
            return;
        }
        FAILS.remove(ip);
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String token = HexFormat.of().formatHex(raw);
        SESSIONS.put(token, now + SESSION_MS);
        ex.getResponseHeaders().add("Set-Cookie",
                COOKIE + "=" + token + "; Path=/; HttpOnly; SameSite=Strict; Max-Age=" + SESSION_MS / 1000);
        redirect(ex, "/");
    }

    private static String sessionToken(HttpExchange ex) {
        String header = ex.getRequestHeaders().getFirst("Cookie");
        if (header == null) return null;
        for (String part : header.split(";")) {
            String p = part.trim();
            if (p.startsWith(COOKIE + "=")) return p.substring(COOKIE.length() + 1);
        }
        return null;
    }

    private static boolean isLogged(HttpExchange ex) {
        String token = sessionToken(ex);
        if (token == null) return false;
        Long exp = SESSIONS.get(token);
        if (exp == null) return false;
        if (exp < System.currentTimeMillis()) {
            SESSIONS.remove(token);
            return false;
        }
        return true;
    }

    private static boolean constantEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ API

    private static void apiList(HttpExchange ex) throws IOException {
        JsonObject out = new JsonObject();
        JsonArray folders = new JsonArray();
        for (String folder : ImageStore.listFolders()) {
            JsonObject fo = new JsonObject();
            fo.addProperty("nom", folder);
            JsonArray imgs = new JsonArray();
            for (String file : ImageStore.listImages(folder)) {
                Path p = ImageStore.resolve(folder + "/" + file);
                JsonObject io = new JsonObject();
                io.addProperty("nom", file);
                io.addProperty("code", AfficheImages.SITE_PREFIX + folder + "/" + file);
                io.addProperty("lien", "/i/" + folder + "/" + file);
                try {
                    io.addProperty("taille", Files.size(p));
                    io.addProperty("date", Files.getLastModifiedTime(p).toMillis());
                } catch (IOException ignored) {}
                imgs.add(io);
            }
            fo.add("images", imgs);
            folders.add(fo);
        }
        out.add("dossiers", folders);
        out.addProperty("port", AfficheConfig.SITE_PORT.get());
        out.addProperty("tailleMaxMo", AfficheConfig.SITE_TAILLE_MAX_MO.get());
        json(ex, 200, out);
    }

    private static void apiCreateFolder(HttpExchange ex) throws IOException {
        JsonObject body = GSON.fromJson(new String(readBody(ex, 4096), StandardCharsets.UTF_8), JsonObject.class);
        String name = body != null && body.has("nom") ? body.get("nom").getAsString() : "";
        Path dir = ImageStore.folder(name);
        if (dir == null) {
            json(ex, 400, error("Nom de dossier invalide (lettres, chiffres, - et _)."));
            return;
        }
        Files.createDirectories(dir);
        JsonObject out = new JsonObject();
        out.addProperty("nom", dir.getFileName().toString());
        json(ex, 200, out);
    }

    private static void apiUpload(HttpExchange ex) throws IOException {
        Map<String, String> q = parseForm(ex.getRequestURI().getRawQuery());
        String folder = ImageStore.sanitizeFolder(q.getOrDefault("dossier", ImageStore.DEFAULT_FOLDER));
        if (folder.isEmpty()) folder = ImageStore.DEFAULT_FOLDER;
        String base = q.getOrDefault("nom", "");
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = ImageStore.sanitize(base, 60);
        if (base.isEmpty()) base = "affiche";
        boolean replace = "1".equals(q.get("remplacer"));

        int max = AfficheConfig.SITE_TAILLE_MAX_MO.get() * 1024 * 1024;
        byte[] data = readBody(ex, max + 1);
        if (data.length > max) {
            json(ex, 413, error("Image trop lourde (max " + AfficheConfig.SITE_TAILLE_MAX_MO.get() + " Mo)."));
            return;
        }
        String ext = ImageStore.detectExtension(data);
        if (ext == null) {
            json(ex, 415, error("Format refusé : seulement PNG ou JPG."));
            return;
        }
        int[] dim = ImageStore.dimensions(data);
        if (dim == null) {
            json(ex, 415, error("Image illisible ou abîmée."));
            return;
        }
        if (ImageStore.tooLarge(dim)) {
            json(ex, 413, error("Image trop grande (" + dim[0] + "×" + dim[1] + ", max 4096×4096)."));
            return;
        }

        Path dir = ImageStore.folder(folder);
        if (dir == null) {
            json(ex, 400, error("Dossier invalide."));
            return;
        }
        Files.createDirectories(dir);

        String name = base + "." + ext;
        if (!replace) {
            int n = 2;
            while (Files.exists(dir.resolve(name))) name = base + "-" + (n++) + "." + ext;
        } else {
            // Remplacer : on supprime l'éventuelle version dans l'autre format
            Files.deleteIfExists(dir.resolve(base + (ext.equals("png") ? ".jpg" : ".png")));
        }
        Path target = ImageStore.resolve(folder + "/" + name);
        if (target == null) {
            json(ex, 400, error("Nom de fichier invalide."));
            return;
        }
        Path tmp = Files.createTempFile(dir, "envoi", ".tmp");
        Files.write(tmp, data);
        Files.move(tmp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

        JsonObject out = new JsonObject();
        out.addProperty("nom", name);
        out.addProperty("code", AfficheImages.SITE_PREFIX + folder + "/" + name);
        out.addProperty("lien", "/i/" + folder + "/" + name);
        out.addProperty("largeur", dim[0]);
        out.addProperty("hauteur", dim[1]);
        json(ex, 200, out);
    }

    private static void apiDelete(HttpExchange ex) throws IOException {
        JsonObject body = GSON.fromJson(new String(readBody(ex, 4096), StandardCharsets.UTF_8), JsonObject.class);
        if (body == null || !body.has("dossier")) {
            json(ex, 400, error("Requête invalide."));
            return;
        }
        String folder = body.get("dossier").getAsString();
        if (body.has("fichier")) {
            Path p = ImageStore.resolve(folder + "/" + body.get("fichier").getAsString());
            if (p == null || !Files.isRegularFile(p)) {
                json(ex, 404, error("Image introuvable."));
                return;
            }
            Files.delete(p);
        } else {
            Path dir = ImageStore.folder(folder);
            if (dir == null || !Files.isDirectory(dir)) {
                json(ex, 404, error("Dossier introuvable."));
                return;
            }
            ImageStore.deleteRecursively(dir);
            ImageStore.root(); // recrée « general » si besoin
        }
        json(ex, 200, new JsonObject());
    }

    // ------------------------------------------------------------------ utilitaires HTTP

    private static byte[] readBody(HttpExchange ex, int limit) throws IOException {
        try (InputStream in = ex.getRequestBody()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int r;
            while ((r = in.read(buf)) != -1) {
                out.write(buf, 0, Math.min(r, Math.max(0, limit - out.size())));
                if (out.size() >= limit) break;
            }
            return out.toByteArray();
        }
    }

    private static Map<String, String> parseForm(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isEmpty()) return map;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            map.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                    URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
        }
        return map;
    }

    private static JsonObject error(String msg) {
        JsonObject o = new JsonObject();
        o.addProperty("erreur", msg);
        return o;
    }

    private static void json(HttpExchange ex, int code, JsonObject obj) throws IOException {
        ex.getResponseHeaders().add("Cache-Control", "no-store");
        send(ex, code, "application/json; charset=utf-8", GSON.toJson(obj).getBytes(StandardCharsets.UTF_8));
    }

    private static void redirect(HttpExchange ex, String location) throws IOException {
        ex.getResponseHeaders().add("Location", location);
        ex.sendResponseHeaders(303, -1);
    }

    private static void send(HttpExchange ex, int code, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().add("Content-Type", type);
        ex.getResponseHeaders().add("X-Content-Type-Options", "nosniff");
        ex.sendResponseHeaders(code, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            try (OutputStream os = ex.getResponseBody()) {
                os.write(body);
            }
        }
    }
}
