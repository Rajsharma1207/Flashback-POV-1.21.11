package dev.tatutoriku.flashbackpov.mixin;

import dev.tatutoriku.flashbackpov.PovRenderer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PlayerMixin {
    // A replay uses RemotePlayer even for the recorder. Restrict the alias to the
    // world render pass so client ticks and network handling keep the real identity.
    @Inject(method = "isLocalPlayer", at = @At("HEAD"), cancellable = true)
    private void pov$renderAsLocal(CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this == PovRenderer.cameraTarget()) cir.setReturnValue(true);
    }
}
