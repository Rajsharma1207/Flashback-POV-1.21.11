package dev.tatutoriku.flashbackpov.mixin;

import dev.tatutoriku.flashbackpov.PovCapture;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class ScreenMixin {
    // The blur itself runs inside GuiRenderer on the game image. Only note that this frame wants it.
    @Inject(method = "renderBlurredBackground", at = @At("HEAD"), require = 0)
    private void pov$blur(CallbackInfo ci) {
        PovCapture.blurRequested();
    }
}
