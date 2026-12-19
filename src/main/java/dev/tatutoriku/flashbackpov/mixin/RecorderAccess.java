package dev.tatutoriku.flashbackpov.mixin;

import com.moulberry.flashback.io.AsyncReplaySaver;
import com.moulberry.flashback.record.Recorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = Recorder.class, remap = false)
public interface RecorderAccess {
    @Accessor("writtenTicks") int pov$tick();
    @Accessor("asyncReplaySaver") AsyncReplaySaver pov$saver();
}
