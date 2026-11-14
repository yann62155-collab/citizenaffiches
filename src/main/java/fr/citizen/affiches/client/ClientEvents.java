package fr.citizen.affiches.client;

import fr.citizen.affiches.CitizenAffiches;
import fr.citizen.affiches.ModRegistry;
import fr.citizen.affiches.item.AfficheItem;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

public final class ClientEvents {

    private ClientEvents() {}

    /** Événements du bus du mod (enregistrements). */
    @EventBusSubscriber(modid = CitizenAffiches.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> ItemProperties.register(ModRegistry.AFFICHE_ITEM.get(),
                    ResourceLocation.fromNamespaceAndPath(CitizenAffiches.MODID, "imprimee"),
                    (stack, level, entity, seed) -> AfficheItem.isPrinted(stack) ? 1F : 0F));
        }

        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(ModRegistry.AFFICHE_BE.get(), AfficheRenderer::new);
        }

        @SubscribeEvent
        public static void registerLayers(RegisterGuiLayersEvent event) {
            event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(CitizenAffiches.MODID, "lecture_affiche"),
                    AfficheViewer::render);
        }

        @SubscribeEvent
        public static void registerReload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) rm -> ImageCache.clearResources());
        }
    }

    /** Événements de jeu. */
    @EventBusSubscriber(modid = CitizenAffiches.MODID, value = Dist.CLIENT)
    public static final class GameBus {

        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            AfficheViewer.tick();
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientAccess.reset();
            ImageCache.clearDownloaded();
        }
    }
}
