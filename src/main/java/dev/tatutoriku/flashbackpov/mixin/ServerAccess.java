package dev.tatutoriku.flashbackpov.mixin;

import com.moulberry.flashback.playback.ReplayServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.nio.file.FileSystem;

@Mixin(value = ReplayServer.class, remap = false)
public interface ServerAccess {
    @Accessor("playbackFileSystem") FileSystem pov$archive();
}
