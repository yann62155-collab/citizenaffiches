package fr.citizen.affiches.web;

import fr.citizen.affiches.AfficheImages;
import net.neoforged.fml.loading.FMLPaths;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Stockage des images des affiches sur le disque du serveur :
 * {@code <dossier du serveur>/citizenaffiches_images/<dossier>/<image>.png|jpg}
 */
public final class ImageStore {

    public static final String DEFAULT_FOLDER = "general";
    private static final int MAX_SIDE = 4096;

    private ImageStore() {}

    public static Path root() {
        Path root = FMLPaths.GAMEDIR.get().resolve("citizenaffiches_images");
        try {
            Files.createDirectories(root.resolve(DEFAULT_FOLDER));
        } catch (IOException ignored) {}
        return root;
    }

    /** « Mon Dossier (Jean) » → « mon_dossier_jean ». Retourne "" si rien d'utilisable. */
    public static String sanitize(String raw, int maxLen) {
        if (raw == null) return "";
        String s = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[\\s.]+", "_")
                .replaceAll("[^a-z0-9_-]", "")
                .replaceAll("_+", "_")
                .replaceAll("^[_-]+|[_-]+$", "");
        return s.length() > maxLen ? s.substring(0, maxLen) : s;
    }

    public static String sanitizeFolder(String raw) {
        return sanitize(raw, 48);
    }

    /** Résout un chemin « dossier/image.ext » en refusant toute sortie du dossier racine. */
    public static Path resolve(String sitePath) {
        if (!AfficheImages.isValidSitePath(sitePath)) return null;
        Path root = root().toAbsolutePath().normalize();
        Path p = root.resolve(sitePath).normalize();
        return p.startsWith(root) ? p : null;
    }

    public static Path folder(String name) {
        String clean = sanitizeFolder(name);
        if (clean.isEmpty()) return null;
        Path root = root().toAbsolutePath().normalize();
        Path p = root.resolve(clean).normalize();
        return p.startsWith(root) && !p.equals(root) ? p : null;
    }

    /** Détecte le format par la signature du fichier ; null si ce n'est ni PNG ni JPEG. */
    public static String detectExtension(byte[] data) {
        if (data.length > 8 && (data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') return "png";
        if (data.length > 3 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) return "jpg";
        return null;
    }

    /** Lit largeur/hauteur sans décoder toute l'image. Retourne null si illisible. */
    public static int[] dimensions(byte[] data) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) return null;
            ImageReader r = readers.next();
            try {
                r.setInput(in);
                return new int[]{r.getWidth(0), r.getHeight(0)};
            } finally {
                r.dispose();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean tooLarge(int[] dim) {
        return dim != null && (dim[0] > MAX_SIDE || dim[1] > MAX_SIDE);
    }

    /** Liste « dossier/image.ext » de toutes les images, triées. */
    public static List<String> listAll() {
        List<String> out = new ArrayList<>();
        for (String folder : listFolders()) {
            for (String file : listImages(folder)) out.add(folder + "/" + file);
        }
        return out;
    }

    public static List<String> listFolders() {
        List<String> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(root())) {
            s.filter(Files::isDirectory)
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.equals(sanitizeFolder(n)) && !n.isEmpty())
                    .sorted()
                    .forEach(out::add);
        } catch (IOException ignored) {}
        return out;
    }

    public static List<String> listImages(String folder) {
        List<String> out = new ArrayList<>();
        Path dir = folder(folder);
        if (dir == null || !Files.isDirectory(dir)) return out;
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .filter(n -> AfficheImages.isValidSitePath(folder + "/" + n))
                    .sorted(Comparator.naturalOrder())
                    .forEach(out::add);
        } catch (IOException ignored) {}
        return out;
    }

    public static void deleteRecursively(Path dir) throws IOException {
        try (Stream<Path> s = Files.walk(dir)) {
            List<Path> paths = s.sorted(Comparator.reverseOrder()).toList();
            for (Path p : paths) Files.deleteIfExists(p);
        }
    }
}
