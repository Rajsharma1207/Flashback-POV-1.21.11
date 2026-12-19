package dev.tatutoriku.flashbackpov.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.tatutoriku.flashbackpov.WorldClock;
import net.minecraft.world.TickRateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TickRateManager.class)
abstract class WorldTickMixin {
    // Flashback already exempts its spectator from the client level's entity freeze.
    // Never change the server manager: it must keep reading replay actions.
    @ModifyReturnValue(method = "runsNormally", at = @At("RETURN"))
    private boolean pov$simulate(boolean vanilla) {
        return vanilla && !WorldClock.holds(this);
    }

    @ModifyReturnValue(method = "isFrozen", at = @At("RETURN"))
    private boolean pov$frozen(boolean vanilla) {
        return vanilla || WorldClock.holds(this);
    }
}
