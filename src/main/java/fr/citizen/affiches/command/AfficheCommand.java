package fr.citizen.affiches.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.citizen.affiches.AfficheConfig;
import fr.citizen.affiches.AfficheImages;
import fr.citizen.affiches.ModRegistry;
import fr.citizen.affiches.block.AfficheBlockEntity;
import fr.citizen.affiches.block.TableauBlockEntity;
import fr.citizen.affiches.web.ImageStore;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/**
 * /affiche image &lt;image|url&gt;   — imprime l'image sur l'affiche regardée (joueurs : leurs affiches, leurs images)
 * /affiche effacer               — vide l'affiche regardée
 * /affiche info                  — affiche l'image de l'affiche regardée
 * /affiche donner &lt;joueurs&gt; &lt;nombre&gt; &lt;image|url&gt; — donne des affiches déjà imprimées
 */
public final class AfficheCommand {

    private AfficheCommand() {}

    private static final String PREFIX = "[Affiches] ";

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // Accessible à tous : les droits sont vérifiés dans applyImage
        // (opérateurs : tout ; joueurs : leurs affiches + leurs images importées).
        dispatcher.register(Commands.literal("affiche")
                .then(Commands.literal("image")
                        .then(Commands.argument("image", StringArgumentType.greedyString())
                                .executes(ctx -> setLooked(ctx, StringArgumentType.getString(ctx, "image")))))
                .then(Commands.literal("effacer")
                        .executes(ctx -> setLooked(ctx, "")))
                .then(Commands.literal("info")
                        .executes(AfficheCommand::info))
                .then(Commands.literal("donner")
                        .requires(src -> src.hasPermission(AfficheConfig.NIVEAU_PERMISSION.get()))
                        .then(Commands.argument("joueurs", EntityArgument.players())
                                .then(Commands.argument("nombre", IntegerArgumentType.integer(1, 64))
                                        .then(Commands.argument("image", StringArgumentType.greedyString())
                                                .executes(AfficheCommand::give))))));
    }

    @Nullable
    private static AfficheBlockEntity lookedAffiche(ServerPlayer player) {
        HitResult hit = player.pick(6.0D, 1.0F, false);
        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
            BlockEntity be = player.level().getBlockEntity(bhr.getBlockPos());
            if (be instanceof AfficheBlockEntity affiche) return affiche;
        }
        return null;
    }

    private static int setLooked(CommandContext<CommandSourceStack> ctx, String raw) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        AfficheBlockEntity be = lookedAffiche(player);
        if (be == null) {
            ctx.getSource().sendFailure(Component.literal(PREFIX + "Regardez une affiche (à moins de 6 blocs)."));
            return 0;
        }
        return applyImage(player, be.getBlockPos(), raw) ? 1 : 0;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        AfficheBlockEntity be = lookedAffiche(player);
        if (be == null) {
            ctx.getSource().sendFailure(Component.literal(PREFIX + "Regardez une affiche."));
            return 0;
        }
        String msg = be.hasImage() ? "Image : " + be.getImage() : "Cette affiche est vierge.";
        ctx.getSource().sendSuccess(() -> Component.literal(PREFIX + msg).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    private static int give(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "joueurs");
        int count = IntegerArgumentType.getInteger(ctx, "nombre");
        String key = validate(ctx.getSource(), StringArgumentType.getString(ctx, "image"));
        if (key == null || key.isEmpty()) {
            if (key != null) ctx.getSource().sendFailure(Component.literal(PREFIX + "Image manquante."));
            return 0;
        }
        for (ServerPlayer target : targets) {
            ItemStack stack = new ItemStack(ModRegistry.AFFICHE_ITEM.get(), count);
            stack.set(ModRegistry.IMAGE.get(), key);
            if (!target.getInventory().add(stack)) target.drop(stack, false);
        }
        ctx.getSource().sendSuccess(() -> Component.literal(PREFIX + count + " affiche(s) « "
                + AfficheImages.displayName(key) + " » donnée(s) à " + targets.size() + " joueur(s).")
                .withStyle(ChatFormatting.GOLD), true);
        return targets.size();
    }

    /** Valide une saisie ; envoie l'erreur et retourne null si refusée. */
    @Nullable
    private static String validate(CommandSourceStack source, String raw) {
        String key = AfficheImages.normalize(raw);
        if (key == null) {
            source.sendFailure(Component.literal(PREFIX + "Image invalide : " + raw
                    + " (exemple : avis_recherche, monpack:annonce ou https://…/image.png)"));
            return null;
        }
        if (AfficheImages.isUrl(key) && !AfficheConfig.AUTORISER_URL.get()) {
            source.sendFailure(Component.literal(PREFIX + "Les images web sont désactivées sur ce serveur."));
            return null;
        }
        return key;
    }

    /** Nom du dossier d'un joueur sur le site : son pseudo en minuscules. */
    public static String playerFolder(ServerPlayer player) {
        return ImageStore.sanitizeFolder(player.getGameProfile().getName());
    }

    /** Point commun commande / éditeur : vérifie les droits et imprime l'image. */
    public static boolean applyImage(ServerPlayer player, BlockPos pos, String raw) {
        CommandSourceStack source = player.createCommandSourceStack();
        if (!player.level().isLoaded(pos)
                || !(player.level().getBlockEntity(pos) instanceof AfficheBlockEntity be)) {
            return false;
        }
        String key = validate(source, raw);
        if (key == null) return false;

        boolean op = player.hasPermissions(AfficheConfig.NIVEAU_PERMISSION.get());
        if (!op) {
            if (be instanceof TableauBlockEntity) {
                source.sendFailure(Component.literal(PREFIX + "Sur un tableau, accrochez une affiche déjà imprimée. "
                        + "Clic droit main vide pour décrocher la vôtre."));
                return false;
            }
            if (!AfficheConfig.IMPORT_JOUEURS.get()) {
                source.sendFailure(Component.literal(PREFIX + "Seul le Conseil royal peut modifier les affiches."));
                return false;
            }
            if (be.getOwner() == null || !be.getOwner().equals(player.getUUID())) {
                source.sendFailure(Component.literal(PREFIX + "Vous ne pouvez modifier que les affiches que vous avez posées."));
                return false;
            }
            String own = AfficheImages.SITE_PREFIX + playerFolder(player) + "/";
            if (!key.isEmpty() && !key.startsWith(own)) {
                source.sendFailure(Component.literal(PREFIX + "Vous ne pouvez utiliser que vos propres images. "
                        + "Importez-en une avec /images import \"lien de l'image\"."));
                return false;
            }
            if (!key.isEmpty()) {
                java.nio.file.Path file = ImageStore.resolve(AfficheImages.sitePath(key));
                if (file == null || !java.nio.file.Files.isRegularFile(file)) {
                    source.sendFailure(Component.literal(PREFIX + "Cette image n'existe pas. Tapez /images liste pour voir les vôtres."));
                    return false;
                }
            }
        }
        if (be instanceof TableauBlockEntity) be.setOwner(key.isEmpty() ? null : player.getUUID());
        be.setImage(key);
        player.sendSystemMessage(Component.literal(PREFIX + (key.isEmpty()
                ? "Affiche effacée."
                : "Affiche imprimée : « " + AfficheImages.displayName(key) + " ».")).withStyle(ChatFormatting.GOLD));
        return true;
    }
}
