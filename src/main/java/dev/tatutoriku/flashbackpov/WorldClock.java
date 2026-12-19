package dev.tatutoriku.flashbackpov;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.record.Recorder;
import dev.tatutoriku.flashbackpov.mixin.RecorderAccess;
import dev.tatutoriku.flashbackpov.mixin.SaverAccess;
import dev.tatutoriku.flashbackpov.mixin.ServerAccess;
import dev.tatutoriku.flashbackpov.track.RecordingRanges;
import net.minecraft.client.Minecraft;
import net.minecraft.world.TickRateManager;

import java.io.IOException;

/** The replay clock advances through a recorded pause, but game simulation does not. */
public final class WorldClock {
    private static ReplayServer replay;
    private static RecordingRanges pauses = RecordingRanges.NONE;
    private static TickRateManager held;

    public static boolean stopped() {
        var mc = Minecraft.getInstance();
        return mc.level != null && (mc.isPaused() || !mc.level.tickRateManager().runsNormally());
    }

    public static void mark(Recorder recorder, int tick) {
        var saver = ((RecorderAccess)recorder).pov$saver();
        var folder = ((SaverAccess)saver).pov$folder();
        saver.submit(ignored -> {
            try {
                RecordingRanges.markWorldPause(folder, tick);
            } catch (IOException | RuntimeException e) {
                FlashbackPov.LOG.warn("Could not save world pause at tick {}", tick, e);
            }
        });
    }

    public static void reset() {
        replay = null;
        held = null;
        pauses = RecordingRanges.NONE;
    }

    // Run before client ticks and render passes. Export can render several frames per tick.
    public static void update() {
        var server = Flashback.getReplayServer();
        if (server != replay) {
            reset();
            if (server == null) return;
            replay = server;
            try {
                pauses = RecordingRanges.worldPauses(((ServerAccess)server).pov$archive().getPath("/"));
            } catch (IOException | RuntimeException e) {
                FlashbackPov.LOG.warn("Ignoring invalid recorded world pauses", e);
            }
        }
        if (server == null || pauses == RecordingRanges.NONE) return;
        var level = Minecraft.getInstance().level;
        held = level != null && pauses.endAt(PovTimeline.replayTime(server)) >= 0 ? level.tickRateManager() : null;
    }

    public static boolean holds(Object manager) { return manager == held; }
    public static boolean frozen() { return held != null; }
}
