package dev.tatutoriku.flashbackpov.mixin;

import com.moulberry.flashback.record.ReplayExporter;
import dev.tatutoriku.flashbackpov.track.Track;
import dev.tatutoriku.flashbackpov.PovExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;
import java.io.IOException;
import java.nio.file.Path;
import java.util.zip.ZipOutputStream;

@Mixin(value = ReplayExporter.class, remap = false)
abstract class ReplayExporterMixin {
    @Inject(method = "export", at = @At("RETURN"))
    private static void pov$saved(Path folder, Path output, String name, CallbackInfo ci) {
        PovExtension.onSaved(folder, output);
    }

    @Inject(method = "export", at = @At(value = "INVOKE", target = "Ljava/util/zip/ZipOutputStream;close()V"))
    private static void pov$includeTrack(Path folder, Path output, String name, CallbackInfo ci,
                                         @Local ZipOutputStream archive) throws IOException {
        Track.include(folder, archive);
    }
}
