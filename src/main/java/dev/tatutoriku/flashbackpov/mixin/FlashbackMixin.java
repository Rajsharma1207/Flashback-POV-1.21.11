package dev.tatutoriku.flashbackpov.mixin;

import com.moulberry.flashback.Flashback;
import dev.tatutoriku.flashbackpov.PovRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Flashback.class, remap = false)
abstract class FlashbackMixin {
    // Hand equipment is also updated between renders by ItemInHandRenderer.tick.
    @Inject(method = "getSpectatingPlayer", at = @At("HEAD"), cancellable = true)
    private static void pov$player(CallbackInfoReturnable<AbstractClientPlayer> cir) {
        var target = PovRenderer.handTarget();
        if (target != null) cir.setReturnValue(target);
    }
}
