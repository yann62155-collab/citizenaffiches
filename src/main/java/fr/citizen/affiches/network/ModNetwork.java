package fr.citizen.affiches.network;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {

    private ModNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("3");
        registrar.playToServer(SetAfficheImagePayload.TYPE, SetAfficheImagePayload.STREAM_CODEC,
                SetAfficheImagePayload::handleOnServer);
        registrar.playToServer(RequestSiteListPayload.TYPE, RequestSiteListPayload.STREAM_CODEC,
                RequestSiteListPayload::handleOnServer);
        registrar.playToServer(RequestImagePayload.TYPE, RequestImagePayload.STREAM_CODEC,
                RequestImagePayload::handleOnServer);
        registrar.playToClient(ImageChunkPayload.TYPE, ImageChunkPayload.STREAM_CODEC,
                ImageChunkPayload::handleOnClient);
        registrar.playToClient(SiteInfoPayload.TYPE, SiteInfoPayload.STREAM_CODEC,
                SiteInfoPayload::handleOnClient);
        registrar.playToClient(SiteListPayload.TYPE, SiteListPayload.STREAM_CODEC,
                SiteListPayload::handleOnClient);
    }
}
