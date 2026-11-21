package fr.citizen.affiches;

import fr.citizen.affiches.command.AfficheCommand;
import fr.citizen.affiches.command.ImagesCommand;
import fr.citizen.affiches.network.ModNetwork;
import fr.citizen.affiches.network.SiteInfoPayload;
import fr.citizen.affiches.web.AfficheWebServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@Mod(CitizenAffiches.MODID)
public final class CitizenAffiches {

    public static final String MODID = "citizenaffiches";

    public CitizenAffiches(IEventBus modBus, ModContainer container) {
        ModRegistry.register(modBus);

        container.registerConfig(ModConfig.Type.SERVER, AfficheConfig.SERVER_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, AfficheConfig.CLIENT_SPEC);

        modBus.addListener(ModNetwork::register);
        modBus.addListener(CitizenAffiches::addToCreativeTabs);

        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
            AfficheCommand.register(event.getDispatcher());
            ImagesCommand.register(event.getDispatcher());
        });

        // Site d'import des images (port 30089 par défaut)
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> AfficheWebServer.start());
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> AfficheWebServer.stop());
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) ->
                fr.citizen.affiches.network.RequestImagePayload.forget(event.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            // Les joueurs sans le mod (ex. console via Geyser) ne reçoivent rien.
            if (event.getEntity() instanceof ServerPlayer player && player.connection.hasChannel(SiteInfoPayload.TYPE)) {
                PacketDistributor.sendToPlayer(player, new SiteInfoPayload(
                        AfficheConfig.SITE_PORT.get(), AfficheConfig.SITE_ADRESSE_PUBLIQUE.get().trim()));
            }
        });
    }

    private static void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ModRegistry.AFFICHE_ITEM.get());
        }
    }
}
