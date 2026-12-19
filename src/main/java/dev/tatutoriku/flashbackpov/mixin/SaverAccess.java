package dev.tatutoriku.flashbackpov.mixin;

import com.moulberry.flashback.io.AsyncReplaySaver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.nio.file.Path;

@Mixin(value = AsyncReplaySaver.class, remap = false)
public interface SaverAccess {
    @Accessor("recordFolder") Path pov$folder();
}
