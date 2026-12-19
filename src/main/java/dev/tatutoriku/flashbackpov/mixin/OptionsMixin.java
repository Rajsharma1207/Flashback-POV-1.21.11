package dev.tatutoriku.flashbackpov.mixin;

import dev.tatutoriku.flashbackpov.PovRenderer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Options.class)
abstract class OptionsMixin {
    @Inject(method = "getCameraType", at = @At("HEAD"), cancellable = true)
    private void pov$firstPerson(CallbackInfoReturnable<CameraType> cir) {
        if (PovRenderer.firstPerson()) cir.setReturnValue(CameraType.FIRST_PERSON);
    }
}
