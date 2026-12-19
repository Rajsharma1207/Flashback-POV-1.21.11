package dev.tatutoriku.flashbackpov.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.moulberry.flashback.record.Recorder;
import dev.tatutoriku.flashbackpov.PovCapture;
import dev.tatutoriku.flashbackpov.PovRecording;
import dev.tatutoriku.flashbackpov.WorldClock;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.nio.file.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Recorder.class, remap = false)
abstract class RecorderMixin implements PovRecording {
    @Unique private boolean pov$enabled = PovRecording.autoStart();

    @Unique private boolean pov$worldStopped;
    @Unique private int pov$beforeTick;

    @Override public boolean pov$enabled() { return pov$enabled; }
    @Override public void pov$setEnabled(boolean enabled) { pov$enabled = enabled; }

    // Only advance Flashback's timeline. Vanilla still pauses the integrated server.
    @ModifyExpressionValue(method = "endTick", at = @At(
            value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;isPaused()Z", remap = true))
    private boolean pov$includeMenus(boolean paused) {
        return paused && !PovRecording.includePause((Recorder)(Object)this);
    }

    @Inject(method = "endTick", at = @At("HEAD"))
    private void pov$flush(boolean close, CallbackInfo ci) {
        pov$beforeTick = ((RecorderAccess)this).pov$tick();
        PovCapture.endTick((Recorder)(Object)this, close);
        if (close) pov$enabled = false;
    }

    // Only a tick actually written to the replay can advance a pause interval.
    @Inject(method = "endTick", at = @At("RETURN"))
    private void pov$worldTick(boolean close, CallbackInfo ci) {
        if (close || ((RecorderAccess)this).pov$tick() <= pov$beforeTick) return;
        var recorder = (Recorder)(Object)this;
        if (!recorder.readyToWrite() || recorder.isPaused()) return;
        boolean stopped = WorldClock.stopped();
        if (stopped != pov$worldStopped) {
            WorldClock.mark(recorder, pov$beforeTick);
            pov$worldStopped = stopped;
        }
    }

    @Inject(method = "finish", at = @At("HEAD"))
    private void pov$release(CallbackInfoReturnable<Path> cir) {
        pov$enabled = false;
        PovCapture.release((Recorder)(Object)this);
    }
}
