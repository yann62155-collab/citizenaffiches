package fr.citizen.affiches.client;

import fr.citizen.affiches.AfficheImages;
import fr.citizen.affiches.network.RequestSiteListPayload;
import fr.citizen.affiches.network.SetAfficheImagePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Éditeur d'affiche (opérateurs) : liste des images disponibles dans
 * assets/&lt;namespace&gt;/textures/affiches/ (mod + packs de ressources) et champ libre pour une URL.
 */
public class AfficheEditScreen extends Screen {

    private static final int PER_PAGE = 8;
    private static final int GOLD = 0xFFB8963E;
    private static final int PARCHMENT = 0xFFE8D9B0;

    private final BlockPos pos;
    private final List<String> available = new ArrayList<>();
    private String value;
    private int page;
    private EditBox input;

    public AfficheEditScreen(BlockPos pos, String current) {
        super(Component.translatable("screen.citizenaffiches.titre"));
        this.pos = pos;
        this.value = current == null ? "" : current;
    }

    private boolean requested;

    /** Appelé quand le serveur envoie la liste des images du site. */
    public void onSiteListReceived() {
        scanImages();
        rebuildWidgets();
    }

    private void scanImages() {
        available.clear();
        // Images du site du serveur en premier (les plus utilisées)
        for (String path : ClientAccess.siteImages()) available.add(AfficheImages.SITE_PREFIX + path);
        int prefix = AfficheImages.TEXTURE_FOLDER.length();
        Minecraft.getInstance().getResourceManager()
                .listResources("textures/affiches", rl -> rl.getPath().endsWith(".png"))
                .keySet().stream()
                .map(rl -> rl.getNamespace() + ":" + rl.getPath().substring(prefix, rl.getPath().length() - 4))
                .sorted()
                .forEach(available::add);
    }

    @Override
    protected void init() {
        if (!requested) {
            requested = true;
            PacketDistributor.sendToServer(RequestSiteListPayload.INSTANCE);
        }
        if (available.isEmpty()) scanImages();
        int pages = Math.max(1, (available.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);

        int left = width / 2 - 160;
        int top = 40;

        // Liste des images
        int start = page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && start + i < available.size(); i++) {
            String key = available.get(start + i);
            String label = (AfficheImages.isSite(key) ? "[" + AfficheImages.sitePath(key).split("/")[0] + "] " : "")
                    + AfficheImages.displayName(key);
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                        value = key;
                        input.setValue(key);
                    })
                    .bounds(left, top + i * 22, 150, 20)
                    .tooltip(Tooltip.create(Component.literal(key)))
                    .build());
        }
        if (pages > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), b -> { page = (page - 1 + pages) % pages; rebuildWidgets(); })
                    .bounds(left, top + PER_PAGE * 22, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal(">"), b -> { page = (page + 1) % pages; rebuildWidgets(); })
                    .bounds(left + 130, top + PER_PAGE * 22, 20, 20).build());
        }

        // Champ libre (clé ou URL)
        input = new EditBox(font, left, height - 56, 320, 18, Component.translatable("screen.citizenaffiches.champ"));
        input.setMaxLength(AfficheImages.MAX_KEY_LENGTH);
        input.setValue(value);
        input.setResponder(s -> value = s);
        addRenderableWidget(input);

        int by = height - 30;
        addRenderableWidget(Button.builder(Component.translatable("screen.citizenaffiches.valider"), b -> send(value))
                .bounds(left, by, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.citizenaffiches.retirer"), b -> send(""))
                .bounds(left + 110, by, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(left + 220, by, 100, 20).build());
    }

    private void send(String raw) {
        PacketDistributor.sendToServer(new SetAfficheImagePayload(pos, raw.trim()));
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 15, GOLD);

        int left = width / 2 - 160;
        if (available.isEmpty()) {
            g.drawString(font, Component.translatable("screen.citizenaffiches.aucune"), left, 44, PARCHMENT);
        }
        g.drawString(font, Component.translatable("screen.citizenaffiches.champ"), left, height - 68, PARCHMENT);

        // Aperçu
        int px = width / 2, py = 40, pw = 160, ph = Math.max(40, height - 120);
        g.fill(px - 2, py - 2, px + pw + 2, py + ph + 2, GOLD);
        g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, 0xFF2A1A0E);

        String key = AfficheImages.normalize(value);
        if (key == null) {
            g.drawCenteredString(font, Component.translatable("screen.citizenaffiches.invalide"), px + pw / 2, py + ph / 2, 0xFFCC5544);
            return;
        }
        if (key.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("screen.citizenaffiches.vide"), px + pw / 2, py + ph / 2, PARCHMENT);
            return;
        }
        ImageCache.Entry img = ImageCache.get(key);
        if (!img.ready() || img.texture() == null) {
            Component msg = img.status() == ImageCache.Status.LOADING
                    ? Component.translatable("screen.citizenaffiches.chargement")
                    : Component.translatable("screen.citizenaffiches.introuvable");
            g.drawCenteredString(font, msg, px + pw / 2, py + ph / 2, PARCHMENT);
            if (!img.error().isEmpty()) {
                g.drawCenteredString(font, Component.literal(img.error()), px + pw / 2, py + ph / 2 + 12, 0xFFD08070);
            }
            return;
        }
        double scale = Math.min(pw / (double) img.width(), ph / (double) img.height());
        int w = (int) (img.width() * scale), h = (int) (img.height() * scale);
        ResourceLocation tex = img.texture();
        g.blit(tex, px + (pw - w) / 2, py + (ph - h) / 2, w, h, 0F, 0F,
                img.width(), img.height(), img.width(), img.height());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
