package dev.tatutoriku.flashbackpov;

import com.mojang.blaze3d.textures.GpuTextureView;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.record.Recorder;
import dev.tatutoriku.flashbackpov.track.Motion;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import org.joml.Matrix4fc;

/**
 * Live recording side. Owns the {@link Capture} of Flashback's current recorder.
 *
 * <p>Since 1.21.6 Minecraft no longer draws the HUD and menus immediately. Gui.render and Screen.render only
 * collect elements, and one GuiRenderer.render call at the end of the frame draws all of them. On frames that take
 * a UI sample, that single call is pointed at our transparent layer instead of the game image, then the layer is
 * read back and composited over the game image. Render thread only.
 */
public final class PovCapture {
    private static Capture capture;
    /** The HUD of this frame goes into the layer. Decided when the HUD is collected. */
    private static boolean armed;
    /** GuiRenderer.render is running and its passes are redirected into the layer. */
    public static boolean capturing;
    /** The currently redirected pass is the one that draws into the layer. Used for blending. */
    public static boolean drawingLayer;
    /** A screen asked for the blurred world as its background this frame. */
    private static boolean blurRequested;
    /** At least one pass was really redirected into the layer during this GuiRenderer.render. */
    private static boolean redirected;
    private static boolean warned;

    // Values vanilla used for the current world frame, sampled once the HUD begins.
    private static Motion.View view;
    private static float fov;
    private static Motion.Hand mainHand, offHand;

    private PovCapture() {}

    static void beginWorld() {
        view = null;
        mainHand = offHand = null;
    }

    static void recordFov(float value) { fov = value; }

    public static boolean wantsCamera() {
        var recorder = Flashback.RECORDER;
        return FlashbackPov.settings.camera && PovRecording.active(recorder)
                && (capture == null || capture.recorder != recorder || capture.needsMotion(Minecraft.getInstance()));
    }

    /** @param transform vanilla's hurt and view bobbing, as one matrix */
    public static void recordView(Matrix4fc transform, float fov) {
        var mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        var player = mc.player;
        if (player == null || camera.entity() != player || !mc.options.getCameraType().isFirstPerson()) return;
        float partial = camera.getPartialTickTime();
        var p = camera.position();
        view = Motion.View.capture(p.x, p.y, p.z, player.getViewYRot(partial), player.getViewXRot(partial), fov, transform);
    }

    static void recordHand(AbstractClientPlayer player, boolean main, float swing, float equip) {
        if (!PovRecording.active(Flashback.RECORDER)) return;
        var mc = Minecraft.getInstance();
        if (player != mc.player || !mc.options.getCameraType().isFirstPerson()
                || mc.gameRenderer.getMainCamera().entity() != player) return;
        if (main) mainHand = Motion.Hand.of(swing, equip);
        else offHand = Motion.Hand.of(swing, equip);
    }

    public static void endTick(Recorder recorder, boolean close) {
        if (capture != null && capture.recorder == recorder) capture.endTick(close);
    }

    static void stopSegment(Recorder recorder) {
        if (capture != null && capture.recorder == recorder) capture.stopSegment();
    }

    public static void release(Recorder recorder) {
        if (capture != null && capture.recorder == recorder) close();
    }

    /** A screen is about to draw the blurred world behind it. */
    public static void blurRequested() {
        blurRequested = true;
    }

    /** Before vanilla collects the HUD. Paused and unpaused menus take the same path. */
    static void beginHud(Minecraft mc, GuiGraphics graphics) {
        armed = false;
        blurRequested = false;
        var recorder = Flashback.RECORDER;
        if (capture != null && capture.recorder != recorder) close();
        boolean pausedMenu = PovRecording.pausedScreen(mc, recorder);
        if (!PovRecording.active(recorder) || !recorder.readyToWrite() || recorder.isPaused()
                || mc.player == null || (mc.isPaused() && !pausedMenu)
                || mc.getOverlay() != null || mc.screen instanceof LevelLoadingScreen)
            return;
        // The HUD and menus are drawn by one call now. Without menu capture, a frame with a menu keeps the last HUD.
        if (mc.screen != null && !FlashbackPov.settings.screens) return;

        var main = mc.getMainRenderTarget();
        if (main.width <= 0 || main.height <= 0) return;
        if (capture == null) capture = new Capture(recorder, main.width, main.height);
        capture.sampleMotion(mc, view, mainHand, offHand, main.width, main.height);
        boolean stableMenu = mc.screen != null && FlashbackPov.settings.screens
                && (pausedMenu || mc.options.getMenuBackgroundBlurriness() > 0);
        armed = capture.prepareUi(stableMenu);
    }

    /** Whether a render pass that targets the game image should draw into the layer instead. */
    public static boolean redirects(GpuTextureView color, GpuTextureView depth) {
        if (!capturing || depth == null) return false;
        var main = Minecraft.getInstance().getMainRenderTarget();
        return color.texture() == main.getColorTexture() && depth.texture() == main.getDepthTexture();
    }

    public static GpuTextureView layerColor() {
        redirected = true;
        return capture.layer.getColorTextureView();
    }

    public static GpuTextureView layerDepth() { return capture.layer.getDepthTextureView(); }

    /** Just before GuiRenderer draws. */
    public static void beginRender() {
        if (!armed || capture == null) return;
        var mc = Minecraft.getInstance();
        var main = mc.getMainRenderTarget();
        float blur = blurRequested
                ? Capture.blurFraction(mc.options.getMenuBackgroundBlurriness(), main.height) : 0;
        capture.begin(main.width, main.height, blur);
        redirected = false;
        capturing = true;
    }

    /** Just after GuiRenderer drew. Reads the layer and puts it over the game image. */
    public static void endRender() {
        armed = false;
        if (!capturing) return;
        capturing = false;
        drawingLayer = false;
        var mc = Minecraft.getInstance();
        if (!redirected) {
            // The game drew its HUD the normal way, so there is nothing in the layer. Never record an empty UI.
            if (!warned) {
                warned = true;
                FlashbackPov.LOG.warn("The HUD pass could not be redirected. The UI will not be recorded.");
            }
            return;
        }
        try {
            capture.sample();
        } catch (RuntimeException e) {
            capture.failed = true;
            FlashbackPov.LOG.error("Failed to read the UI layer", e);
        } finally {
            UiBlit.composite(capture.layer.getColorTextureView(), mc.getMainRenderTarget());
        }
    }

    /** Flashback can keep one recorder across server transfers. Preserve its writer and cursor IDs. */
    static void disconnect() {
        if (capture != null && capture.recorder == Flashback.RECORDER) capture.stopSegment();
        else close();
    }

    static void close() {
        capturing = armed = drawingLayer = false;
        if (capture != null) capture.close();
        capture = null;
        beginWorld();
    }
}
