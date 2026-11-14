package fr.citizen.affiches;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Gestion des « clés » d'image d'une affiche.
 * <ul>
 *   <li>Image du mod / d'un pack de ressources : {@code citizenaffiches:avis_recherche}
 *       → texture {@code assets/citizenaffiches/textures/affiches/avis_recherche.png}</li>
 *   <li>Image du site du serveur : {@code site:dossier/image.png} — l'adresse du serveur
 *       est résolue côté client, donc le code reste valable même si l'IP change.</li>
 *   <li>Image web : {@code https://exemple.fr/mon_image.png}</li>
 * </ul>
 */
public final class AfficheImages {

    public static final int MAX_KEY_LENGTH = 512;
    public static final String TEXTURE_FOLDER = "textures/affiches/";

    private AfficheImages() {}

    public static final String SITE_PREFIX = "site:";
    private static final java.util.regex.Pattern SITE_PATH =
            java.util.regex.Pattern.compile("[a-z0-9_-]{1,48}/[a-z0-9_-]{1,64}\\.(png|jpg)");

    public static boolean isSite(String key) {
        return key.startsWith(SITE_PREFIX);
    }

    /** "site:dossier/image.png" → "dossier/image.png" */
    public static String sitePath(String key) {
        return key.substring(SITE_PREFIX.length());
    }

    public static boolean isValidSitePath(String path) {
        return SITE_PATH.matcher(path).matches();
    }

    public static boolean isUrl(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        return k.startsWith("https://") || k.startsWith("http://");
    }

    /**
     * Normalise une saisie utilisateur. Retourne {@code ""} pour « pas d'image »,
     * {@code null} si la saisie est invalide.
     */
    @Nullable
    public static String normalize(@Nullable String input) {
        if (input == null) return "";
        String s = input.trim();
        if (s.isEmpty()) return "";
        if (s.length() > MAX_KEY_LENGTH) return null;
        if (isUrl(s)) {
            return s.contains(" ") ? null : s;
        }
        if (s.toLowerCase(Locale.ROOT).startsWith(SITE_PREFIX)) {
            String path = s.substring(SITE_PREFIX.length()).toLowerCase(Locale.ROOT);
            return isValidSitePath(path) ? SITE_PREFIX + path : null;
        }
        s = s.toLowerCase(Locale.ROOT);
        if (s.endsWith(".png")) s = s.substring(0, s.length() - 4);
        if (!s.contains(":")) s = CitizenAffiches.MODID + ":" + s;
        ResourceLocation rl = ResourceLocation.tryParse(s);
        return rl == null ? null : rl.toString();
    }

    /** Texture correspondant à une clé de ressource (pas une URL). */
    @Nullable
    public static ResourceLocation textureOf(String key) {
        if (key.isEmpty() || isUrl(key) || isSite(key)) return null;
        ResourceLocation rl = ResourceLocation.tryParse(key);
        if (rl == null) return null;
        return ResourceLocation.fromNamespaceAndPath(rl.getNamespace(), TEXTURE_FOLDER + rl.getPath() + ".png");
    }

    /** Nom lisible pour les infobulles / messages. */
    public static String displayName(String key) {
        if (key.isEmpty()) return "";
        if (isSite(key)) {
            String p = sitePath(key);
            String file = p.substring(p.indexOf('/') + 1);
            file = file.substring(0, file.lastIndexOf('.')).replace('_', ' ');
            return file.isEmpty() ? p : Character.toUpperCase(file.charAt(0)) + file.substring(1);
        }
        if (isUrl(key)) {
            String noQuery = key.split("[?#]", 2)[0];
            int slash = noQuery.lastIndexOf('/');
            String file = slash >= 0 ? noQuery.substring(slash + 1) : noQuery;
            return file.isEmpty() ? "image web" : file;
        }
        ResourceLocation rl = ResourceLocation.tryParse(key);
        String path = rl == null ? key : rl.getPath();
        int slash = path.lastIndexOf('/');
        if (slash >= 0) path = path.substring(slash + 1);
        path = path.replace('_', ' ');
        return path.isEmpty() ? key : Character.toUpperCase(path.charAt(0)) + path.substring(1);
    }
}
