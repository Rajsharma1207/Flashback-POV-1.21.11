package dev.tatutoriku.flashbackpov.mixin;

import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DeltaTracker.Timer.class)
public interface TimerAccess {
    // Vanilla freezes the public partial tick for the world, but continues ticking menus.
    @Accessor("deltaTickResidual") float pov$uiPartialTick();
}
