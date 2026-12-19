package dev.tatutoriku.flashbackpov.mixin;

import dev.tatutoriku.flashbackpov.PovRenderer;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("RETURN"))
    private void pov$setup(CallbackInfo ci) {
        if ((Object)this != net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera()) return;
        var view = PovRenderer.view();
        if (view != null) {
            setPosition(view.x(), view.y(), view.z());
            setRotation(view.yaw(), view.pitch());
        }
    }
}
