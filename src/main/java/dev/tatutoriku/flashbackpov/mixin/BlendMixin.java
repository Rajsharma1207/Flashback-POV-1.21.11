package dev.tatutoriku.flashbackpov.mixin;

import com.mojang.blaze3d.opengl.GlStateManager;
import dev.tatutoriku.flashbackpov.PovCapture;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(GlStateManager.class)
abstract class BlendMixin {
    // Minecraft normally overwrites destination alpha. Accumulate coverage for overlapping UI layers.
    @ModifyVariable(method = "_blendFuncSeparate", at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 0)
    private static int pov$alpha(int destinationAlpha) {
        return PovCapture.drawingLayer && destinationAlpha == GL11.GL_ZERO
                ? GL11.GL_ONE_MINUS_SRC_ALPHA : destinationAlpha;
    }
}
