package dev.tatutoriku.flashbackpov.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.tatutoriku.flashbackpov.PovCapture;
import org.spongepowered.asm.mixin.Mixin;

import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Supplier;

@Mixin(GlCommandEncoder.class)
abstract class GlCommandEncoderMixin {
    // While the GUI is captured, its pass onto the game image (the only one that has a depth attachment)
    // draws into the capture layer instead. Passes onto other textures, such as blur, are untouched.
    @WrapMethod(method = "createRenderPass", require = 0)
    private RenderPass pov$redirect(Supplier<String> label, GpuTextureView color, OptionalInt clearColor,
                                    GpuTextureView depth, OptionalDouble clearDepth,
                                    Operation<RenderPass> original) {
        boolean redirect = PovCapture.redirects(color, depth);
        PovCapture.drawingLayer = redirect;
        if (redirect) {
            color = PovCapture.layerColor();
            depth = PovCapture.layerDepth();
        }
        return original.call(label, color, clearColor, depth, clearDepth);
    }
}
