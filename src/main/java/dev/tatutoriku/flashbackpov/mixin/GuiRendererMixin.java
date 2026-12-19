package dev.tatutoriku.flashbackpov.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import dev.tatutoriku.flashbackpov.PovCapture;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
    // The one call that actually draws the HUD and menus of a frame.
    @WrapMethod(method = "render", require = 0)
    private void pov$layer(GpuBufferSlice fog, Operation<Void> original) {
        PovCapture.beginRender();
        try {
            original.call(fog);
        } finally {
            PovCapture.endRender();
        }
    }
}
