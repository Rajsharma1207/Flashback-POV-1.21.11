package dev.tatutoriku.flashbackpov;

import com.moulberry.flashback.record.Recorder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;

/** Each Flashback recorder owns its toggle, including recordings started by command. */
public interface PovRecording {
    boolean pov$enabled();
    void pov$setEnabled(boolean enabled);

    static boolean autoStart() { return FlashbackPov.settings.start == PovSettings.Start.AUTO; }

    static boolean active(Recorder recorder) {
        return recorder != null && ((PovRecording)recorder).pov$enabled();
    }

    static boolean includePause(Recorder recorder) {
        var settings = FlashbackPov.settings;
        if (!settings.screens || !settings.pausedMenus || !active(recorder) || recorder.isPaused()) return false;
        var mc = Minecraft.getInstance();
        return mc.player != null && mc.screen != null && mc.getOverlay() == null
                && !(mc.screen instanceof LevelLoadingScreen);
    }

    static boolean pausedScreen(Minecraft mc, Recorder recorder) {
        if (mc.screen == null || !includePause(recorder)) return false;
        // Vanilla updates isPaused after swapping buffers, one frame after opening Esc.
        var server = mc.getSingleplayerServer();
        return mc.isPaused() || (server != null && !server.isPublished() && mc.screen.isPauseScreen());
    }

    static void set(Recorder recorder, boolean enabled) {
        if (recorder == null || enabled == active(recorder)) return;
        if (!enabled) PovCapture.stopSegment(recorder);
        ((PovRecording)recorder).pov$setEnabled(enabled);
    }
}
