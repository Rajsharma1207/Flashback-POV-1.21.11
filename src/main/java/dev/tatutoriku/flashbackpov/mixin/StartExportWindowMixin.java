package dev.tatutoriku.flashbackpov.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.ui.ImGuiHelper;
import com.moulberry.flashback.editor.ui.windows.StartExportWindow;
import com.moulberry.flashback.exporting.ExportSettings;
import com.moulberry.flashback.state.EditorStateManager;
import dev.tatutoriku.flashbackpov.PovTimeline;
import dev.tatutoriku.flashbackpov.track.ScreenSizes;
import imgui.moulberry90.ImGui;
import net.minecraft.client.resources.language.I18n;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

@Mixin(value = StartExportWindow.class, remap = false)
abstract class StartExportWindowMixin {
    @Shadow @Final private static int[] startEndTick;
    @Unique private static ScreenSizes pov$sizes;
    @Unique private static ScreenSizes.Size pov$selected;
    @Unique private static Boolean pov$override;
    @Unique private static int pov$start, pov$end, pov$first;

    @Inject(method="open",at=@At("RETURN"))
    private static void pov$open(CallbackInfo ci) {
        pov$override=null;
        pov$selected=null;
        pov$sizes=null;
        pov$start=Integer.MIN_VALUE;
        var server=Flashback.getReplayServer();
        if (server==null) return;
        try {
            pov$sizes=ScreenSizes.load(((ServerAccess)server).pov$archive().getPath("/"));
        } catch (IOException | RuntimeException ignored) {
            // Missing/corrupt optional metadata must never prevent a manual export.
        }
    }

    @Unique private static ScreenSizes.Size pov$resolve() {
        if (pov$sizes==null) return null;
        if (pov$start!=startEndTick[0] || pov$end!=startEndTick[1]) {
            pov$start=startEndTick[0];
            pov$end=startEndTick[1];
            pov$first=PovTimeline.firstActive(EditorStateManager.getCurrent(),pov$start,pov$end);
        }
        return pov$sizes.at(pov$first<0 ? Math.max(0,pov$start) : pov$first);
    }

    @WrapOperation(method="render", at=@At(value="INVOKE",ordinal=0,
            target="Lcom/moulberry/flashback/editor/ui/ImGuiHelper;inputInt(Ljava/lang/String;[I)Z"))
    private static boolean pov$resolution(String label, int[] manual, Operation<Boolean> original) {
        var size=pov$resolve();
        boolean match=size!=null && (pov$override==null ? pov$first>=0 : pov$override);
        if (size==null) ImGui.beginDisabled();
        try {
            if (ImGui.checkbox(I18n.get("flashback_pov.match"),match) && size!=null) {
                match=!match;
                pov$override=match;
            }
        } finally { if (size==null) ImGui.endDisabled(); }
        ImGuiHelper.tooltip(I18n.get(size==null?"flashback_pov.match_missing":"flashback_pov.match_tip"));
        pov$selected=match?size:null;
        if (!match) return original.call(label,manual);
        // Keep Flashback's manual values intact even on cancel or when opening another replay.
        ImGui.beginDisabled();
        try {
            original.call(label,new int[]{size.videoWidth(),size.videoHeight()});
            return false;
        } finally { ImGui.endDisabled(); }
    }

    @Inject(method="createExportSettings", at=@At("RETURN"), cancellable=true)
    private static void pov$apply(CallbackInfoReturnable<CompletableFuture<ExportSettings>> cir) {
        var size=pov$selected;
        if (size==null) return;
        // Freeze the selection before the asynchronous file dialog returns, including queued jobs.
        cir.setReturnValue(cir.getReturnValue().thenApply(s -> s==null ? null : new ExportSettings(
                s.name(),s.editorState(),s.initialCameraPosition(),s.initialCameraYaw(),s.initialCameraPitch(),
                size.videoWidth(),size.videoHeight(),s.startTick(),s.endTick(),s.framerate(),s.resetRng(),
                s.container(),s.codec(),s.encoder(),s.bitrate(),s.transparent(),s.ssaa(),s.noGui(),
                s.recordAudio(),s.stereoAudio(),s.audioCodec(),s.output(),s.pngSequenceFormat())));
    }
}
