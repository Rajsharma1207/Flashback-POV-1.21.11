package dev.tatutoriku.flashbackpov;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.moulberry.flashback.record.Recorder;
import dev.tatutoriku.flashbackpov.mixin.RecorderAccess;
import dev.tatutoriku.flashbackpov.mixin.SaverAccess;
import dev.tatutoriku.flashbackpov.mixin.TimerAccess;
import dev.tatutoriku.flashbackpov.track.Track;
import dev.tatutoriku.flashbackpov.track.ScreenSizes;
import dev.tatutoriku.flashbackpov.track.Motion;
import dev.tatutoriku.flashbackpov.track.CursorShape;
import dev.tatutoriku.flashbackpov.track.RecordingRanges;
import com.sun.jna.Platform;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import org.lwjgl.glfw.GLFW;

import static org.lwjgl.opengl.GL30.*;

final class Capture {
    final Recorder recorder;
    final TextureTarget layer;
    private final Track.Writer writer;
    private final Readback readback = new Readback(this);
    private final Path folder;
    private final Map<Long, Integer> shapes = new HashMap<>();
    private final List<Motion.Frame> samples = new ArrayList<>();
    private boolean nativeCursor = Platform.isWindows();
    private volatile boolean motionFailed;
    private TextureTarget reduced;
    private boolean saveUi;
    private float blur;
    private ScreenSizes.Size screen;
    private double time, nextUi = -1, nextMotion = -1;
    private boolean inSegment;
    private double previousEnd = -1;
    volatile boolean failed;

    Capture(Recorder recorder, int w, int h) {
        this.recorder = recorder;
        var saver = ((RecorderAccess) recorder).pov$saver();
        folder = ((SaverAccess) saver).pov$folder();
        writer = new Track.Writer(folder);
        layer = new TextureTarget("flashback_pov ui layer", w, h, true);
    }

    /** Scale the colour of {@code src} into {@code dest}, filtered. Premultiplied colour stays correct. */
    private static void copyColor(GpuTexture src, int sw, int sh, GpuTexture dest, int dw, int dh) {
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        int oldRead = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int oldDraw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        if (scissor) glDisable(GL_SCISSOR_TEST);
        try {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, Readback.fbo(src));
            glReadBuffer(GL_COLOR_ATTACHMENT0);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, Readback.fbo(dest));
            glDrawBuffer(GL_COLOR_ATTACHMENT0);
            glBlitFramebuffer(0, 0, sw, sh, 0, 0, dw, dh, GL_COLOR_BUFFER_BIT, GL_LINEAR);
        } finally {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, oldRead);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, oldDraw);
            if (scissor) glEnable(GL_SCISSOR_TEST);
        }
    }

    /** Clear the layer to transparent black and match it to the game image size. */
    void begin(int w, int h, float blur) {
        this.blur = blur;
        if (layer.width != w || layer.height != h) layer.resize(w, h);
        RenderSystem.getDevice().createCommandEncoder()
                .clearColorAndDepthTextures(layer.getColorTexture(), 0, layer.getDepthTexture(), 1.0);
    }

    /** Menu blur radius, as a fraction of the frame height. 0 when no menu blurs the world. */
    static float blurFraction(int radius, int height) {
        return radius < 1 ? 0 : Math.min(Track.MAX_BLUR, (float) radius / height);
    }

    private int shapeId(Minecraft mc) {
        if (!nativeCursor) return 0;
        try {
            boolean overGame = mc.isWindowActive() && GLFW.glfwGetWindowAttrib(
                    mc.getWindow().handle(), GLFW.GLFW_HOVERED) == GLFW.GLFW_TRUE;
            long handle = WindowsCursor.current(overGame);
            Integer known = shapes.get(handle);
            if (known != null) return known;
            if (shapes.size() >= 32) return 0;
            CursorShape shape = WindowsCursor.read(handle);
            if (shape == null) return 0;
            int id = shapes.size() + 1;
            shapes.put(handle, id);
            recorder.submitCustomTask(ignored -> {
                try { shape.save(folder, id); }
                catch (IOException | RuntimeException e) { FlashbackPov.LOG.warn("Could not save cursor", e); }
            });
            return id;
        } catch (LinkageError | RuntimeException e) {
            nativeCursor = false;
            FlashbackPov.LOG.warn("System cursor unavailable", e);
            return 0;
        }
    }

    private double now(Minecraft mc) {
        int tick = ((RecorderAccess)recorder).pov$tick();
        var timer = mc.getDeltaTracker();
        float partial = timer instanceof TimerAccess clock
                ? clock.pov$uiPartialTick() : timer.getGameTimeDeltaPartialTick(true);
        // Vanilla can restore an older residual on the frame that closes a paused menu.
        return Math.max(time, tick + Math.clamp(partial, 0, 0.999999));
    }

    private void mark(double boundary, boolean start) {
        ((RecorderAccess)recorder).pov$saver().submit(ignored -> {
            if (start) writer.beginRange();
            try { RecordingRanges.mark(folder, boundary); }
            catch (IOException | RuntimeException e) {
                FlashbackPov.LOG.error("Could not save POV recording boundary", e);
            }
        });
    }

    void stopSegment() {
        if (!inSegment) return;
        endTick(true); // Drain GPU reads and motion samples before writing the stop marker.
        previousEnd = Math.max(Math.nextUp(time), now(Minecraft.getInstance()));
        mark(previousEnd, false);
        inSegment = false;
        nextUi = nextMotion = -1;
    }

    boolean needsMotion(Minecraft mc) {
        return !motionFailed && now(mc)>=nextMotion;
    }

    void sampleMotion(Minecraft mc, Motion.View view, Motion.Hand mainHand, Motion.Hand offHand,
                      int width, int height) {
        time = Math.max(previousEnd, now(mc));
        if (!inSegment) {
            mark(previousEnd < 0 && time <= 2 ? 0 : time, true);
            inSegment = true;
        }
        if (screen==null || screen.width()!=width || screen.height()!=height) {
            var size=new ScreenSizes.Size(width,height);
            screen=size;
            double tick=time;
            recorder.submitCustomTask(ignored -> {
                try { ScreenSizes.append(folder,tick,size); }
                catch (IOException e) { FlashbackPov.LOG.warn("Cannot save screen dimensions",e); }
            });
        }
        if (motionFailed || time < nextMotion) return;
        nextMotion = deadline(time, nextMotion, 20.0 / FlashbackPov.settings.motionFps);
        Motion.Pointer pointer = null;
        if (FlashbackPov.settings.cursor && FlashbackPov.settings.screens && mc.screen != null && !mc.mouseHandler.isMouseGrabbed()) {
            var window = mc.getWindow();
            var pos = Track.Cursor.at(mc.mouseHandler.xpos(), mc.mouseHandler.ypos(),
                    window.getScreenWidth(), window.getScreenHeight());
            if (pos != null) pointer = new Motion.Pointer(pos, shapeId(mc), window.getScreenWidth(), window.getScreenHeight());
        }
        samples.add(new Motion.Frame(time, view, pointer, mainHand, offHand));
    }

    void endTick(boolean close) {
        if (!RenderSystem.isOnRenderThread() || !recorder.readyToWrite()) return;
        if (!samples.isEmpty()) {
            var batch = List.copyOf(samples);
            samples.clear();
            recorder.submitCustomTask(ignored -> {
                try { Motion.append(folder, batch); }
                catch (IOException | RuntimeException e) {
                    motionFailed = true;
                    FlashbackPov.LOG.error("POV motion capture stopped", e);
                }
            });
        }
        if (!failed && (close || recorder.isPaused())) {
            try { readback.drain(true); }
            catch (RuntimeException e) {
                failed = true;
                FlashbackPov.LOG.warn("Could not flush pending UI samples", e);
            }
        }
    }

    // Keep fractional slack across frames. After a stall skip missed deadlines instead of bursting.
    private static double deadline(double time, double next, double step) {
        return next < 0 || time - next >= step ? time + step : next + step;
    }

    boolean prepareUi(boolean stableMenu) {
        if (failed) return false;
        saveUi = needsUi();
        // Keep the same blend and blur path between samples without reading more pixels.
        return saveUi || (stableMenu && !failed);
    }

    private boolean needsUi() {
        if (time < nextUi) return false;
        try { readback.drain(false); }
        catch (RuntimeException e) {
            failed=true;
            FlashbackPov.LOG.warn("Could not drain POV buffer",e);
            return false;
        }
        return !readback.full();
    }

    void sample() {
        if (!saveUi) return;
        nextUi = deadline(time, nextUi, 20.0 / FlashbackPov.settings.uiFps);

        GpuTexture source = layer.getColorTexture();
        int w = layer.width, h = layer.height;
        double ratio = FlashbackPov.settings.quality.scale(w,h);
        if (ratio < 1) {
            w = Math.max(1, (int)Math.round(w * ratio));
            h = Math.max(1, (int)Math.round(h * ratio));
            if ((long)w*h>Track.MAX_PIXELS) w=Track.MAX_PIXELS/h;
            if (reduced == null) reduced = new TextureTarget("flashback_pov reduced ui", w, h, false);
            else if (reduced.width != w || reduced.height != h) reduced.resize(w, h);
            copyColor(source, layer.width, layer.height, reduced.getColorTexture(), w, h);
            source = reduced.getColorTexture();
        }
        readback.issue(time, w, h, blur, source);
    }

    void submit(double time, int width, int height, byte[] pixels, float blur, Runnable recycle) {
        // Flashback drains this queue before exporting or discarding a recording.
        recorder.submitCustomTask(ignored -> {
            try {
                if (!failed) writer.append(time, width, height, pixels, null, blur);
            } catch (IOException | RuntimeException e) {
                failed = true;
                FlashbackPov.LOG.error("Stopping POV capture for this recording", e);
            } finally {
                recycle.run();
            }
        });
    }

    void close() {
        readback.close();
        layer.destroyBuffers();
        if (reduced != null) reduced.destroyBuffers();
    }
}
