package dev.tatutoriku.flashbackpov.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.moulberry.flashback.Flashback;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

// Iris bypasses GameRenderer.renderItemInHand for both shader passes.
// Optional: if Iris changes these methods the hands simply fall back to Iris's own checks.
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pathways.HandRenderer", remap = false)
abstract class IrisHandMixin {
    @ModifyExpressionValue(method = "canRender", require = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;getPlayerMode()Lnet/minecraft/world/level/GameType;"))
    private GameType pov$mode(GameType mode) {
        var player = Flashback.getSpectatingPlayer();
        return player == null ? mode : player.isSpectator() ? GameType.SPECTATOR : GameType.SURVIVAL;
    }

    @WrapOperation(method = "isHandTranslucent", require = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/client/player/LocalPlayer;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack pov$stack(LocalPlayer local, EquipmentSlot slot, Operation<ItemStack> original) {
        var player = Flashback.getSpectatingPlayer();
        return player == null ? original.call(local, slot) : player.getItemBySlot(slot);
    }
}
