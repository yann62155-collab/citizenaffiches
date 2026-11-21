package fr.citizen.affiches.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import fr.citizen.affiches.AfficheConfig;
import fr.citizen.affiches.AfficheImages;
import fr.citizen.affiches.web.ImageImporter;
import fr.citizen.affiches.web.ImageStore;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Commandes joueurs :
 * <pre>
 * /images import "lien de l'image"  — télécharge l'image dans le dossier du joueur sur le site
 * /images liste                     — ses images, avec la commande prête à copier
 * /images supprimer &lt;image&gt;         — supprime une de ses images
 * </pre>
 */
public final class ImagesCommand {

    private ImagesCommand() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PREFIX = "[Affiches] ";

    private static final ExecutorService IMPORTS = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "CitizenAffiches-Import");
        t.setDaemon(true);
        return t;
    });
    private static final Map<UUID, Long> LAST_IMPORT = new ConcurrentHashMap<>();
    private static final Set<UUID> IN_PROGRESS = ConcurrentHashMap.newKeySet();

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("images")
                .then(Commands.literal("import")
                        .then(Commands.argument("lien", StringArgumentType.greedyString())
                                .executes(ctx -> importImage(ctx, StringArgumentType.getString(ctx, "lien")))))
                .then(Commands.literal("liste")
                        .executes(ImagesCommand::list))
                .then(Commands.literal("supprimer")
                        .then(Commands.argument("image", StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    if (ctx.getSource().getEntity() instanceof ServerPlayer p) {
                                        return SharedSuggestionProvider.suggest(
                                                ImageStore.listImages(AfficheCommand.playerFolder(p)), b);
                                    }
                                    return b.buildFuture();
                                })
                                .executes(ImagesCommand::delete))));
    }

    // ------------------------------------------------------------------ import

    private static int importImage(CommandContext<CommandSourceStack> ctx, String link) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayerOrException();
        boolean op = player.hasPermissions(AfficheConfig.NIVEAU_PERMISSION.get());

        if (!op && !AfficheConfig.IMPORT_JOUEURS.get()) {
            src.sendFailure(Component.literal(PREFIX + "L'import d'images est désactivé sur ce serveur."));
            return 0;
        }
        UUID id = player.getUUID();
        if (IN_PROGRESS.contains(id)) {
            src.sendFailure(Component.literal(PREFIX + "Un import est déjà en cours, patientez."));
            return 0;
        }
        long now = System.currentTimeMillis();
        long wait = LAST_IMPORT.getOrDefault(id, 0L) + AfficheConfig.IMPORT_DELAI.get() * 1000L - now;
        if (!op && wait > 0) {
            src.sendFailure(Component.literal(PREFIX + "Patientez encore " + (wait / 1000 + 1) + " s avant un nouvel import."));
            return 0;
        }
        String folder = AfficheCommand.playerFolder(player);
        if (folder.isEmpty()) {
            src.sendFailure(Component.literal(PREFIX + "Pseudo incompatible avec le site."));
            return 0;
        }
        int count = ImageStore.listImages(folder).size();
        int max = AfficheConfig.IMPORT_MAX_IMAGES.get();
        if (!op && count >= max) {
            src.sendFailure(Component.literal(PREFIX + "Vous avez déjà " + count + " images (maximum " + max
                    + "). Supprimez-en une avec /images supprimer <image>."));
            return 0;
        }

        IN_PROGRESS.add(id);
        LAST_IMPORT.put(id, now);
        player.sendSystemMessage(Component.literal(PREFIX + "Importation de l'image…").withStyle(ChatFormatting.GRAY));

        MinecraftServer server = player.server;
        int maxBytes = AfficheConfig.SITE_TAILLE_MAX_MO.get() * 1024 * 1024;
        IMPORTS.execute(() -> {
            String file = null;
            String error = null;
            try {
                file = ImageImporter.importInto(folder, link, maxBytes);
                LOGGER.info("[Affiches] {} a importé {}/{}", player.getGameProfile().getName(), folder, file);
            } catch (ImageImporter.ImportException e) {
                error = e.getMessage();
            } catch (Throwable t) {
                LOGGER.warn("[Affiches] Import impossible : {}", t.toString());
                error = "Erreur inattendue pendant l'import.";
            }
            String fFile = file, fError = error;
            server.execute(() -> {
                IN_PROGRESS.remove(id);
                ServerPlayer online = server.getPlayerList().getPlayer(id);
                if (online == null) return;
                if (fError != null) {
                    LAST_IMPORT.remove(id); // pas de délai après un échec
                    online.sendSystemMessage(Component.literal(PREFIX + fError).withStyle(ChatFormatting.RED));
                    return;
                }
                sendReady(online, folder + "/" + fFile, true);
            });
        });
        return 1;
    }

    /** Message avec la commande cliquable / à copier pour imprimer l'image sur une affiche. */
    private static void sendReady(ServerPlayer player, String sitePath, boolean justImported) {
        String command = "/affiche image " + AfficheImages.SITE_PREFIX + sitePath;
        if (justImported) {
            player.sendSystemMessage(Component.literal(PREFIX + "Image importée ! Regardez votre affiche puis utilisez :")
                    .withStyle(ChatFormatting.GOLD));
        }
        MutableComponent cmd = Component.literal(command)
                .withStyle(s -> s.withColor(ChatFormatting.YELLOW).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.literal("Cliquer : met la commande dans le chat"))));
        MutableComponent copy = Component.literal(" [Copier]")
                .withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, command))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.literal("Copier la commande"))));
        player.sendSystemMessage(Component.literal("  ").append(cmd).append(copy));
    }

    // ------------------------------------------------------------------ liste / suppression

    private static int list(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String folder = AfficheCommand.playerFolder(player);
        List<String> images = ImageStore.listImages(folder);
        if (images.isEmpty()) {
            player.sendSystemMessage(Component.literal(PREFIX + "Vous n'avez aucune image. "
                    + "Importez-en une avec /images import \"lien de l'image\".").withStyle(ChatFormatting.GOLD));
            return 0;
        }
        player.sendSystemMessage(Component.literal(PREFIX + "Vos images (" + images.size() + "/"
                + AfficheConfig.IMPORT_MAX_IMAGES.get() + ") — cliquez pour les mettre sur votre affiche :")
                .withStyle(ChatFormatting.GOLD));
        for (String img : images) sendReady(player, folder + "/" + img, false);
        return images.size();
    }

    private static int delete(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String folder = AfficheCommand.playerFolder(player);
        String name = StringArgumentType.getString(ctx, "image").toLowerCase(java.util.Locale.ROOT);
        Path file = ImageStore.resolve(folder + "/" + name);
        if (file == null || !Files.isRegularFile(file)) {
            ctx.getSource().sendFailure(Component.literal(PREFIX + "Image introuvable. Tapez /images liste."));
            return 0;
        }
        try {
            Files.delete(file);
        } catch (Exception e) {
            ctx.getSource().sendFailure(Component.literal(PREFIX + "Suppression impossible."));
            return 0;
        }
        player.sendSystemMessage(Component.literal(PREFIX + "Image « " + name + " » supprimée.").withStyle(ChatFormatting.GOLD));
        return 1;
    }
}
