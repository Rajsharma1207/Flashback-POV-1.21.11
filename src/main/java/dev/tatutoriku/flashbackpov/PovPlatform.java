package dev.tatutoriku.flashbackpov;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class PovPlatform implements ClientModInitializer {
    @Override public void onInitializeClient() {
        FlashbackPov.initialize(FabricLoader.getInstance().getConfigDir());
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h) ->
                PovControls.addButtons(mc,screen,w,h,Screens.getButtons(screen)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(PovRenderer::disconnect));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> PovRenderer.close());
    }

    public static boolean isTracking(Entity entity, ServerPlayer player) {
        return PlayerLookup.tracking(entity).contains(player);
    }
}
