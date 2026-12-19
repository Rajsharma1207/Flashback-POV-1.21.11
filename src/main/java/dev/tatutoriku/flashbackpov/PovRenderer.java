package dev.tatutoriku.flashbackpov;

import com.mojang.blaze3d.systems.RenderSystem;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.state.EditorStateManager;
import dev.tatutoriku.flashbackpov.mixin.GameRendererAccess;
import dev.tatutoriku.flashbackpov.track.Motion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;

/**
 * Per-frame entry points for the mixins. Replay playback (first-person view and recorded UI) lives here;
 * live recording is delegated to {@link PovCapture}. Render thread only.
 */
public final class PovRenderer {
    private static Playback playback;
    private static Motion.View view;
    private static AbstractClientPlayer target;
    private static boolean renderingWorld, replayLayer;

    private PovRenderer() {}

    public static AbstractClientPlayer cameraTarget() {
        return renderingWorld && target != null && RenderSystem.isOnRenderThread() ? target : null;
    }

    public static AbstractClientPlayer handTarget() {
        return target != null && !target.isRemoved() && target.level() == Minecraft.getInstance().level ? target : null;
    }

    public static void beginWorld() {
        WorldClock.update();
        PovCapture.beginWorld();
        var mc = Minecraft.getInstance();
        var previous = target;
        target = null;
        view = null;
        renderingWorld = true;
        replayLayer = false;
        var server = Flashback.getReplayServer();
        if (playback != null && playback.server != server) closePlayback();
        if (server == null || !FlashbackPov.settings.playback || mc.level == null) return;
        double time = PovTimeline.replayTime(server);
        var id = PovTimeline.select(EditorStateManager.getCurrent(), time);
        if (id == null) return;
        boolean self = PovKeyframe.SELF.equals(id);
        for (var player : mc.level.players()) {
            if (player != mc.player && !player.isRemoved() && (self ? player.getId() == server.getLocalPlayerId() : id.equals(player.getUUID()))) {
                target = player;
                break;
            }
        }
        // The recorder entity can arrive after frame zero. Camera samples are already in the archive.
        boolean local = self || target != null && target.getId() == server.getLocalPlayerId();
        if (!local && target == null) return;
        if (playback == null || !playback.owner.equals(id)) {
            closePlayback();
            playback = new Playback(server, id, local);
        }
        view = playback.prepare(time);
        if (playback.inGap()) target = null;
        replayLayer = target != null || local;
        if (target != null && target != previous) ((GameRendererAccess) mc.gameRenderer).pov$hands().tick();
    }

    public static void endWorld() { renderingWorld = false; }

    public static boolean firstPerson() { return renderingWorld && (target != null || view != null); }

    public static Motion.View view() { return view; }

    public static float fov(float value) {
        PovCapture.recordFov(value);
        if (view == null) return value;
        var editor = EditorStateManager.getCurrent();
        return editor != null && editor.replayVisuals.overrideFov ? value : view.fov();
    }

    public static Motion.Hand handProgress(AbstractClientPlayer player, boolean main, float swing, float equip) {
        if (!renderingWorld) return null;
        if (player == target && playback != null) return playback.hand(main);
        PovCapture.recordHand(player, main, swing, equip);
        return null;
    }

    /** Replaces vanilla's HUD with the recorded UI when one is shown. Returns true if it did. */
    public static boolean begin(GuiGraphics graphics) {
        var mc = Minecraft.getInstance();
        var server = Flashback.getReplayServer();
        if (server != null && replayLayer && FlashbackPov.settings.playback && playback != null && playback.server == server) {
            return playback.draw(mc, graphics);
        }
        PovCapture.beginHud(mc, graphics);
        return false;
    }

    static void disconnect() {
        WorldClock.reset();
        PovCapture.disconnect();
        closePlayback();
        target = null;
        view = null;
    }

    public static void close() {
        PovCapture.close();
        closePlayback();
        target = null;
        view = null;
        renderingWorld = replayLayer = false;
    }

    private static void closePlayback() {
        if (playback != null) playback.close();
        playback = null;
    }
}
