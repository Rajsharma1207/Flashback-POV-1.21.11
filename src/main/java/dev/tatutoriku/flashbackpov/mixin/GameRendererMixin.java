package dev.tatutoriku.flashbackpov.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.tatutoriku.flashbackpov.PovCapture;
import dev.tatutoriku.flashbackpov.PovRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow protected abstract void bobHurt(PoseStack stack, float tick);
    @Shadow protected abstract void bobView(PoseStack stack, float tick);
    @Shadow protected abstract float getFov(Camera camera, float partial, boolean useFovSetting);

    @WrapMethod(method = "renderLevel")
    private void pov$world(DeltaTracker timer, Operation<Void> original) {
        try {
            PovRenderer.beginWorld();
            pov$captureView(timer);
            original.call(timer);
        } finally {
            PovRenderer.endWorld();
        }
    }

    // The camera, field of view and bobbing vanilla is about to use for this world frame.
    // Computed here instead of intercepting vanilla's own matrix maths, which no longer has a stable shape.
    @org.spongepowered.asm.mixin.Unique
    private void pov$captureView(DeltaTracker timer) {
        if (!PovCapture.wantsCamera()) return;
        var mc = Minecraft.getInstance();
        float partial = timer.getGameTimeDeltaPartialTick(true);
        var stack = new PoseStack();
        bobHurt(stack, partial);
        if (mc.options.bobView().get()) bobView(stack, partial);
        PovCapture.recordView(stack.last().pose(), getFov(mc.gameRenderer.getMainCamera(), partial, true));
    }

    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;getFov(Lnet/minecraft/client/Camera;FZ)F"), require = 0)
    private float pov$fov(float value) {
        return PovRenderer.fov(value);
    }

    // This pair runs for both the world and the hand. Apply the recorded combined transform once.
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void pov$applyBob(PoseStack stack, float partial, CallbackInfo ci) {
        var view = PovRenderer.view();
        if (view != null) {
            stack.mulPose(view.transform());
            ci.cancel();
        }
    }

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void pov$skipDuplicateBob(CallbackInfo ci) {
        if (PovRenderer.view() != null) ci.cancel();
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"))
    private void pov$begin(Gui gui, GuiGraphics graphics, DeltaTracker timer, Operation<Void> original) {
        if (!PovRenderer.begin(graphics)) original.call(gui, graphics, timer);
    }
}
