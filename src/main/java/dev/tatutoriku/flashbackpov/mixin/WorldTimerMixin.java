package dev.tatutoriku.flashbackpov.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.tatutoriku.flashbackpov.WorldClock;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DeltaTracker.Timer.class)
abstract class WorldTimerMixin {
    // Match vanilla tick freeze even when Flashback resets the export timer each frame.
    @ModifyReturnValue(method = "getGameTimeDeltaPartialTick", at = @At("RETURN"))
    private float pov$worldPartial(float partial, boolean ignoreFreeze) {
        return !ignoreFreeze && WorldClock.frozen() ? 1.0f : partial;
    }
}
