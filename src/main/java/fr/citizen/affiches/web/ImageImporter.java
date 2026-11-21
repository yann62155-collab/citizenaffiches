package fr.citizen.affiches.web;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Locale;

/**
 * Import d'une image depuis un lien donné par un joueur ({@code /images import <lien>}).
 * <p>
 * Sécurité : on ne lit QUE des images.
 * <ul>
 *   <li>http/https uniquement, jamais vers une adresse locale ou privée (redirections revérifiées) ;</li>
 *   <li>le serveur doit annoncer un type {@code image/*} ;</li>
 *   <li>signature du fichier vérifiée (PNG, JPEG, GIF ou BMP), taille et dimensions limitées ;</li>
 *   <li>l'image est décodée puis <b>réenregistrée en PNG</b> : rien d'autre que les pixels n'est conservé.</li>
 * </ul>
 */
public final class ImageImporter {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_REDIRECTS = 4;

    private ImageImporter() {}

    /** Erreur affichable au joueur. */
    public static final class ImportException extends Exception {
        public ImportException(String message) { super(message); }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER) // suivies à la main pour revérifier chaque adresse
            .build();

    /**
     * Télécharge, vérifie et enregistre l'image dans le dossier du joueur.
     * Appel bloquant : à lancer hors du fil principal du serveur.
     *
     * @return le nom du fichier créé (ex. « avis_recherche.png »)
     */
    public static String importInto(String folder, String rawUrl, int maxBytes) throws ImportException {
        URI uri = parse(rawUrl);
        byte[] data = download(uri, maxBytes);

        String kind = detect(data);
        if (kind == null) throw new ImportException("Ce lien ne contient pas une image PNG, JPG, GIF ou BMP.");

        int[] dim = ImageStore.dimensions(data);
        if (dim == null) throw new ImportException("Image illisible ou abîmée.");
        if (ImageStore.tooLarge(dim)) {
            throw new ImportException("Image trop grande (" + dim[0] + "×" + dim[1] + ", max 4096×4096).");
        }

        byte[] png = reencodePng(data);

        Path dir = ImageStore.folder(folder);
        if (dir == null) throw new ImportException("Nom de dossier invalide.");
        try {
            Files.createDirectories(dir);
            String base = baseName(uri);
            String name = base + ".png";
            int n = 2;
            while (Files.exists(dir.resolve(name))) {
                name = base + "-" + (n++) + ".png";
            }
            Path target = ImageStore.resolve(folder + "/" + name);
            if (target == null) throw new ImportException("Nom de fichier invalide.");
            Path tmp = Files.createTempFile(dir, "import", ".tmp");
            Files.write(tmp, png);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            return name;
        } catch (IOException e) {
            LOGGER.warn("[Affiches] Enregistrement impossible : {}", e.toString());
            throw new ImportException("Impossible d'enregistrer l'image sur le serveur.");
        }
    }

    // ------------------------------------------------------------------ étapes

    private static URI parse(String raw) throws ImportException {
        String s = raw == null ? "" : raw.trim();
        if (s.length() >= 2 && (s.startsWith("\"") && s.endsWith("\"") || s.startsWith("'") && s.endsWith("'"))) {
            s = s.substring(1, s.length() - 1).trim();
        }
        if (s.isEmpty()) throw new ImportException("Donnez le lien de l'image : /images import \"https://…\"");
        if (s.length() > 2000 || s.contains(" ")) throw new ImportException("Lien invalide.");
        try {
            URI uri = URI.create(s);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) throw new ImportException("Le lien doit commencer par https://");
            if (uri.getHost() == null || uri.getUserInfo() != null) throw new ImportException("Lien invalide.");
            return uri;
        } catch (IllegalArgumentException e) {
            throw new ImportException("Lien invalide.");
        }
    }

    private static byte[] download(URI start, int maxBytes) throws ImportException {
        URI uri = start;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            checkPublicHost(uri);
            HttpResponse<InputStream> resp;
            try {
                HttpRequest req = HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofSeconds(20))
                        .header("User-Agent", "CitizenAffiches/1.2 (Minecraft)")
                        .header("Accept", "image/png,image/jpeg,image/gif,image/bmp;q=0.9")
                        .GET().build();
                resp = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
            } catch (IOException | InterruptedException | IllegalArgumentException e) {
                throw new ImportException("Impossible de joindre ce lien.");
            }
            int code = resp.statusCode();
            if (code >= 300 && code < 400) {
                closeQuietly(resp.body());
                String loc = resp.headers().firstValue("Location").orElse(null);
                if (loc == null) throw new ImportException("Lien invalide (redirection vide).");
                uri = uri.resolve(loc);
                String sc = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
                if (!sc.equals("http") && !sc.equals("https")) throw new ImportException("Lien invalide.");
                continue;
            }
            try (InputStream in = resp.body()) {
                if (code / 100 != 2) throw new ImportException("Le site de l'image a répondu : erreur " + code + ".");
                String type = resp.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT);
                if (!type.startsWith("image/")) {
                    throw new ImportException("Ce lien n'est pas une image (c'est une page web ?). "
                            + "Faites clic droit sur l'image → « Copier l'adresse de l'image ».");
                }
                long declared = resp.headers().firstValueAsLong("Content-Length").orElse(-1);
                if (declared > maxBytes) throw new ImportException(tooHeavy(maxBytes));
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int r;
                while ((r = in.read(buf)) != -1) {
                    out.write(buf, 0, r);
                    if (out.size() > maxBytes) throw new ImportException(tooHeavy(maxBytes));
                }
                return out.toByteArray();
            } catch (IOException e) {
                throw new ImportException("Téléchargement interrompu.");
            }
        }
        throw new ImportException("Trop de redirections.");
    }

    /** Refuse localhost, réseau local, adresses privées, etc. (protection du serveur). */
    private static void checkPublicHost(URI uri) throws ImportException {
        String host = uri.getHost();
        if (host == null) throw new ImportException("Lien invalide.");
        InetAddress[] addrs;
        try {
            addrs = InetAddress.getAllByName(host);
        } catch (IOException e) {
            throw new ImportException("Adresse introuvable : " + host);
        }
        for (InetAddress a : addrs) {
            boolean uniqueLocalV6 = a instanceof Inet6Address && (a.getAddress()[0] & 0xFE) == 0xFC;
            if (a.isLoopbackAddress() || a.isAnyLocalAddress() || a.isLinkLocalAddress()
                    || a.isSiteLocalAddress() || a.isMulticastAddress() || uniqueLocalV6
                    || isCgnat(a)) {
                throw new ImportException("Ce lien pointe vers une adresse interdite.");
            }
        }
    }

    private static boolean isCgnat(InetAddress a) {
        byte[] b = a.getAddress();
        return b.length == 4 && (b[0] & 0xFF) == 100 && (b[1] & 0xC0) == 64; // 100.64.0.0/10
    }

    /** Signature réelle du fichier, indépendamment de ce que dit le site. */
    private static String detect(byte[] d) {
        if (d.length > 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "png";
        if (d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) return "jpg";
        if (d.length > 6 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F' && d[3] == '8') return "gif";
        if (d.length > 2 && d[0] == 'B' && d[1] == 'M') return "bmp";
        return null;
    }

    private static byte[] reencodePng(byte[] data) throws ImportException {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(data));
            if (img == null) throw new ImportException("Image illisible ou abîmée.");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(img, "png", out)) throw new ImportException("Conversion de l'image impossible.");
            return out.toByteArray();
        } catch (IOException | RuntimeException e) {
            throw new ImportException("Image illisible ou abîmée.");
        }
    }

    /** Nom tiré de la fin du lien : « …/Avis%20Recherche.jpg?x=1 » → « avis_recherche ». */
    private static String baseName(URI uri) {
        String path = uri.getPath() == null ? "" : uri.getPath();
        int slash = path.lastIndexOf('/');
        String file = slash >= 0 ? path.substring(slash + 1) : path;
        int dot = file.lastIndexOf('.');
        if (dot > 0) file = file.substring(0, dot);
        String clean = ImageStore.sanitize(file, 40);
        return clean.isEmpty() ? "image" : clean;
    }

    private static String tooHeavy(int maxBytes) {
        return "Image trop lourde (max " + (maxBytes / (1024 * 1024)) + " Mo).";
    }

    private static void closeQuietly(InputStream in) {
        try {
            in.close();
        } catch (IOException ignored) {}
    }
}
