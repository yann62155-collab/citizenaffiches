package fr.citizen.affiches;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class AfficheConfig {

    private AfficheConfig() {}

    // ---------- SERVEUR (config/…/citizenaffiches-server.toml dans le monde) ----------
    public static final ModConfigSpec SERVER_SPEC;
    public static final ModConfigSpec.IntValue NIVEAU_PERMISSION;
    public static final ModConfigSpec.BooleanValue AUTORISER_URL;
    public static final ModConfigSpec.BooleanValue SITE_ACTIF;
    public static final ModConfigSpec.IntValue SITE_PORT;
    public static final ModConfigSpec.ConfigValue<String> SITE_IDENTIFIANT;
    public static final ModConfigSpec.ConfigValue<String> SITE_MOT_DE_PASSE;
    public static final ModConfigSpec.ConfigValue<String> SITE_ADRESSE_PUBLIQUE;
    public static final ModConfigSpec.IntValue SITE_TAILLE_MAX_MO;
    public static final ModConfigSpec.BooleanValue IMPORT_JOUEURS;
    public static final ModConfigSpec.IntValue IMPORT_MAX_IMAGES;
    public static final ModConfigSpec.IntValue IMPORT_DELAI;

    // ---------- CLIENT (config/citizenaffiches-client.toml) ----------
    public static final ModConfigSpec CLIENT_SPEC;
    public static final ModConfigSpec.DoubleValue DISTANCE_OUVERTURE;
    public static final ModConfigSpec.DoubleValue DISTANCE_RECUL;
    public static final ModConfigSpec.DoubleValue TAILLE_ECRAN;
    public static final ModConfigSpec.BooleanValue TEXTE_AIDE;

    static {
        ModConfigSpec.Builder s = new ModConfigSpec.Builder();
        s.push("affiches");
        NIVEAU_PERMISSION = s
                .comment("Niveau d'opérateur requis pour choisir l'image d'une affiche (clic droit / commande /affiche).")
                .defineInRange("niveauPermission", 2, 0, 4);
        AUTORISER_URL = s
                .comment("Autoriser les images venant d'une adresse web (https://…png/jpg).",
                         "Si false, seules les images du mod / du pack de ressources sont acceptées.")
                .define("autoriserUrl", true);
        s.pop();

        s.push("site");
        SITE_ACTIF = s
                .comment("Lancer le site d'import d'images des affiches avec le serveur.")
                .define("actif", true);
        SITE_PORT = s
                .comment("Port du site (doit être ouvert chez l'hébergeur).")
                .defineInRange("port", 30089, 1, 65535);
        SITE_IDENTIFIANT = s
                .comment("Identifiant de connexion au site.")
                .define("identifiant", "conseil royal");
        SITE_MOT_DE_PASSE = s
                .comment("Mot de passe de connexion au site.")
                .define("motDePasse", "2007");
        SITE_ADRESSE_PUBLIQUE = s
                .comment("Adresse (IP ou domaine, sans port) à laquelle les joueurs téléchargent les images.",
                         "Vide = la même adresse que celle utilisée pour se connecter au serveur Minecraft.")
                .define("adressePublique", "mc312.boxtoplay.com");
        SITE_TAILLE_MAX_MO = s
                .comment("Taille maximale d'une image importée, en Mo.")
                .defineInRange("tailleMaxMo", 8, 1, 50);
        s.pop();

        s.push("joueurs");
        IMPORT_JOUEURS = s
                .comment("Autoriser les joueurs à importer leurs images avec /images import \"lien\".")
                .define("importActif", true);
        IMPORT_MAX_IMAGES = s
                .comment("Nombre maximum d'images dans le dossier d'un joueur (les opérateurs ne sont pas limités).")
                .defineInRange("maxImagesParJoueur", 20, 1, 1000);
        IMPORT_DELAI = s
                .comment("Délai en secondes entre deux imports d'un même joueur.")
                .defineInRange("delaiSecondes", 30, 0, 3600);
        s.pop();
        SERVER_SPEC = s.build();

        ModConfigSpec.Builder c = new ModConfigSpec.Builder();
        c.push("affichage");
        DISTANCE_OUVERTURE = c
                .comment("Distance maximale (en blocs, depuis les yeux) pour que l'affiche s'ouvre quand on la regarde.")
                .defineInRange("distanceOuverture", 2.5D, 1.0D, 6.0D);
        DISTANCE_RECUL = c
                .comment("De combien de blocs il faut reculer pour que l'affiche se range.")
                .defineInRange("distanceRecul", 1.0D, 0.25D, 4.0D);
        TAILLE_ECRAN = c
                .comment("Part de la hauteur de l'écran occupée par l'image (0.3 à 1.0).")
                .defineInRange("tailleEcran", 0.8D, 0.3D, 1.0D);
        TEXTE_AIDE = c
                .comment("Afficher « Reculez pour ranger l'affiche » sous l'image.")
                .define("texteAide", true);
        c.pop();
        CLIENT_SPEC = c.build();
    }
}
