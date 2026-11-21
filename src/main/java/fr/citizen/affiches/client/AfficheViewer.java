package fr.citizen.affiches.client;

import fr.citizen.affiches.AfficheConfig;
import fr.citizen.affiches.AfficheImages;
import fr.citizen.affiches.block.AfficheBlockEntity;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Lecture d'affiche en plein écran.
 * <p>
 * S'ouvre quand le joueur regarde une affiche de près, se range dès qu'il recule
 * d'un bloc (configurable). Pour la rouvrir, il faut détourner le regard puis la regarder à nouveau.
 */
public final class AfficheViewer {

    private AfficheViewer() {}

    private static final float FADE_SPEED = 0.25F;

    @Nullable private static BlockPos openPos;      // affiche actuellement ouverte
    @Nullable private static BlockPos dismissedPos; // affiche rangée, en attente que le joueur détourne le regard
    private static String shownImage = "";          // image dessinée (gardée pendant le fondu de sortie)
    private static double closestDistance;          // distance mini atteinte depuis l'ouverture
    private static float alpha, prevAlpha;
    @Nullable private static Level lastLevel;

    public static void forceClose() {
        if (openPos != null) dismissedPos = openPos;
        openPos = null;
    }

    private static double horizontalDistance(Vec3 playerPos, BlockPos pos) {
        double dx = playerPos.x - (pos.getX() + 0.5D);
        double dz = playerPos.z - (pos.getZ() + 0.5D);
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Appelé à chaque tick client. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        prevAlpha = alpha;

        if (mc.player == null || mc.level == null) {
            openPos = dismissedPos = null;
            alpha = prevAlpha = 0F;
            shownImage = "";
            lastLevel = null;
            return;
        }
        if (mc.level != lastLevel) { // changement de monde / dimension
            openPos = dismissedPos = null;
            alpha = prevAlpha = 0F;
            lastLevel = mc.level;
        }

        // Affiche visée par le réticule, à portée d'ouverture
        BlockPos looked = null;
        HitResult hit = mc.hitResult;
        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK
                && mc.level.getBlockEntity(bhr.getBlockPos()) instanceof AfficheBlockEntity be && be.hasImage()) {
            double eyeDist = mc.player.getEyePosition().distanceTo(bhr.getLocation());
            if (eyeDist <= AfficheConfig.DISTANCE_OUVERTURE.get()) looked = bhr.getBlockPos();
        }

        // Le joueur a détourné le regard : l'affiche rangée peut de nouveau s'ouvrir.
        if (dismissedPos != null && !dismissedPos.equals(looked)) dismissedPos = null;

        if (openPos != null) {
            if (!(mc.level.getBlockEntity(openPos) instanceof AfficheBlockEntity be) || !be.hasImage()) {
                openPos = null; // affiche cassée ou effacée
            } else {
                shownImage = be.getImage();
                double dist = horizontalDistance(mc.player.position(), openPos);
                closestDistance = Math.min(closestDistance, dist);
                if (dist - closestDistance >= AfficheConfig.DISTANCE_RECUL.get()) {
                    dismissedPos = openPos; // il a reculé d'un bloc : on range
                    openPos = null;
                }
            }
        } else if (looked != null && !looked.equals(dismissedPos) && mc.screen == null) {
            openPos = looked;
            closestDistance = horizontalDistance(mc.player.position(), looked);
            if (mc.level.getBlockEntity(looked) instanceof AfficheBlockEntity be) shownImage = be.getImage();
        }

        alpha = openPos != null ? Math.min(1F, alpha + FADE_SPEED) : Math.max(0F, alpha - FADE_SPEED);
        if (alpha <= 0F && openPos == null) shownImage = "";
    }

    /** Calque HUD dessiné par-dessus tout le reste. */
    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        float a = Mth.lerp(delta.getGameTimeDeltaPartialTick(false), prevAlpha, alpha);
        if (a <= 0.01F || shownImage.isEmpty() || mc.options.hideGui) return;

        int sw = g.guiWidth(), sh = g.guiHeight();
        g.fill(0, 0, sw, sh, argb(a * 0.65F, 0x000000));

        ImageCache.Entry img = ImageCache.get(shownImage);
        if (!img.ready() || img.texture() == null) {
            String txt = img.status() == ImageCache.Status.LOADING
                    ? "Chargement de l'affiche…"
                    : "Image introuvable : " + AfficheImages.displayName(shownImage);
            g.drawCenteredString(mc.font, Component.literal(txt), sw / 2, sh / 2 - 8, argb(a, 0xE8D9B0));
            if (!img.error().isEmpty()) {
                g.drawCenteredString(mc.font, Component.literal(img.error()), sw / 2, sh / 2 + 6, argb(a * 0.8F, 0xD08070));
            }
            return;
        }

        double maxH = sh * AfficheConfig.TAILLE_ECRAN.get();
        double maxW = sw * 0.9D;
        double scale = Math.min(maxW / img.width(), maxH / img.height());
        int w = Math.max(1, (int) (img.width() * scale));
        int h = Math.max(1, (int) (img.height() * scale));
        int x = (sw - w) / 2;
        int y = (sh - h) / 2 - (AfficheConfig.TEXTE_AIDE.get() ? 6 : 0);

        // Cadre or ancien / bois sombre
        g.fill(x - 4, y - 4, x + w + 4, y + h + 4, argb(a, 0x2A1A0E));
        g.fill(x - 3, y - 3, x + w + 3, y + h + 3, argb(a, 0xB8963E));
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, argb(a, 0x2A1A0E));

        g.setColor(1F, 1F, 1F, a);
        g.blit(img.texture(), x, y, w, h, 0F, 0F, img.width(), img.height(), img.width(), img.height());
        g.setColor(1F, 1F, 1F, 1F);

        if (AfficheConfig.TEXTE_AIDE.get()) {
            g.drawCenteredString(mc.font, Component.translatable("hud.citizenaffiches.reculer"),
                    sw / 2, y + h + 8, argb(a * 0.85F, 0xD8C8A0));
        }
    }

    private static int argb(float alpha, int rgb) {
        int a = Mth.clamp((int) (alpha * 255F), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
