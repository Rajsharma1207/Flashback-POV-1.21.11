package dev.tatutoriku.flashbackpov.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.ext.ItemInHandRendererExt;
import dev.tatutoriku.flashbackpov.PovRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class HandProgressMixin {
    // Vanilla and Flashback both reach this point, including the Iris first-person passes.
    // Override render arguments only. Never swing the editor player or change gameplay state.
    @WrapMethod(method = "renderArmWithItem")
    private void pov$hand(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                          float swing, ItemStack stack, float equip, PoseStack pose,
                          SubmitNodeCollector collector, int light, Operation<Void> original) {
        var recorded = PovRenderer.handProgress(player, hand == InteractionHand.MAIN_HAND, swing, equip);
        if (recorded != null) {
            swing = recorded.swing();
            equip = recorded.equip();
        }
        original.call(player, partial, pitch, hand, swing, stack, equip, pose, collector, light);
    }

    // Iris draws the hands through this method itself instead of GameRenderer. Flashback's own hand override
    // does not run there, so draw the followed player's hands the same way Flashback does.
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true, require = 0)
    private void pov$irisHands(float partial, PoseStack pose, SubmitNodeCollector collector, LocalPlayer local,
                               int light, CallbackInfo ci) {
        var player = Flashback.getSpectatingPlayer();
        if (player == null || player == local) return;
        float t = player.level().tickRateManager().isEntityFrozen(player) ? 1 : partial;
        ((ItemInHandRendererExt) this).flashback$renderHandsWithItems(t, pose, collector, player, light, null);
        ci.cancel();
    }
}
