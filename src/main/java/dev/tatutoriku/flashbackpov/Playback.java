package dev.tatutoriku.flashbackpov;

import com.mojang.blaze3d.platform.NativeImage;
import com.moulberry.flashback.playback.ReplayServer;
import dev.tatutoriku.flashbackpov.mixin.ServerAccess;
import dev.tatutoriku.flashbackpov.track.Track;
import dev.tatutoriku.flashbackpov.track.Motion;
import dev.tatutoriku.flashbackpov.track.CursorShape;
import dev.tatutoriku.flashbackpov.track.RecordingRanges;
import com.sun.jna.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.UUID;

final class Playback {
    final ReplayServer server;
    private Track.Reader reader;
    private Path root;
    private Motion.Reader motion;
    private final java.util.List<PovExtension.Source> clips = new java.util.ArrayList<>();
    private RecordingRanges ranges;
    private Motion.Frame frame;
    private double time;
    private boolean active, motionFailed;
    private int cursorId = -1;
    private CursorShape shape;
    private long uploaded = -1;
    private long opacityRevision = -1;
    private boolean opaque;
    private int width, height;
    private boolean failed;
    private final Layer ui = new Layer("ui");
    private final Layer cursorImage = new Layer("cursor");

    /**
     * An RGBA image the GUI can draw, replaced when its size changes. Recorded images are bottom-up premultiplied.
     * The GUI blends with straight alpha, so rows are flipped and un-premultiplied while they are copied.
     */
    private static final class Layer {
        private final Identifier id;
        private DynamicTexture texture;
        private int width, height;

        Layer(String name) {
            id = Identifier.fromNamespaceAndPath("flashback_pov", "playback_" + name);
        }

        /** Make sure an image of this size exists. */
        void ensure(int w, int h) {
            if (texture != null && width == w && height == h) return;
            release();
            width = w;
            height = h;
            var image = new NativeImage(NativeImage.Format.RGBA, w, h, true);
            texture = new DynamicTexture(() -> "flashback_pov " + id.getPath(), image);
            Minecraft.getInstance().getTextureManager().register(id, texture);
        }

        /** Copy rows {@code [first, first+rows)} of a bottom-up image. {@code flip} is false for top-down data. */
        void write(byte[] rgba, int first, int rows, boolean bottomUp) {
            ByteBuffer out = MemoryUtil.memByteBuffer(texture.getPixels().getPointer(), width * height * 4);
            byte[] row = new byte[width * 4];
            for (int r = first; r < first + rows; r++) {
                System.arraycopy(rgba, r * width * 4, row, 0, row.length);
                for (int i = 0; i < row.length; i += 4) {
                    int a = row[i + 3] & 255;
                    if (a == 0 || a == 255) continue;
                    row[i] = (byte) Math.min(255, ((row[i] & 255) * 255 + a / 2) / a);
                    row[i + 1] = (byte) Math.min(255, ((row[i + 1] & 255) * 255 + a / 2) / a);
                    row[i + 2] = (byte) Math.min(255, ((row[i + 2] & 255) * 255 + a / 2) / a);
                }
                out.put((bottomUp ? height - 1 - r : r) * width * 4, row, 0, row.length);
            }
            texture.upload();
        }

        /** Draw the whole image into the given rectangle, in GUI coordinates. */
        void draw(GuiGraphics graphics, float x, float y, float w, float h) {
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(x, y);
            pose.scale(w, h);
            graphics.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, 1, 1, 1, 1, 0xFFFFFFFF);
            pose.popMatrix();
        }

        void release() {
            if (texture != null) Minecraft.getInstance().getTextureManager().release(id);
            texture = null;
        }
    }

    final UUID owner;
    /** @param local the replay's own recorder; otherwise an extension supplies the clips */
    Playback(ReplayServer server, UUID owner, boolean local) {
        this.server = server;
        this.owner = owner;
        var base = ((ServerAccess)server).pov$archive().getPath("/");
        try {
            if (!local) {
                if (PovExtension.instance==null) { ranges=RecordingRanges.NONE; return; }
                clips.addAll(PovExtension.instance.sources(base,owner));
                if (clips.isEmpty()) { ranges=RecordingRanges.NONE; return; }
                base=clips.getFirst().root();
            }
            open(base);
        }
        catch (IOException | RuntimeException e) {
            ranges = RecordingRanges.NONE;
            FlashbackPov.LOG.warn("Invalid POV intervals, using Flashback playback", e);
        }
    }

    private void open(Path path) throws IOException {
        var intervals = RecordingRanges.load(path);
        if (reader!=null) close();
        root = path;
        ranges = intervals;
        reader = new Track.Reader(root);
        motion = new Motion.Reader(root);
        uploaded = opacityRevision = cursorId = -1;
        width = height = 0;
        failed = motionFailed = false;
    }

    boolean inGap() { return !clips.isEmpty() && time < 0; }

    Motion.View prepare(double time) {
        if (!clips.isEmpty()) {
            double hostTime=time;
            time=-1;
            for (var clip:clips) {
                double local=clip.time().applyAsDouble(hostTime);
                if (local<0) continue;
                try {
                    if (!clip.root().equals(root)) open(clip.root());
                    time=local;
                } catch (IOException e) { FlashbackPov.LOG.warn("Invalid POV clip",e); }
                break;
            }
        }
        time=ranges.playbackTime(time);
        this.time = time;
        frame = null;
        double end = ranges.endAt(time);
        active = end >= 0;
        if (!active) return null;
        if (!motionFailed) {
            try { frame = motion.at(time, FlashbackPov.settings.interpolateLook, end); }
            catch (IOException | RuntimeException e) {
                motionFailed = true;
                FlashbackPov.LOG.warn("Invalid POV motion, using Flashback camera", e);
            }
        }
        return FlashbackPov.settings.camera && frame != null ? frame.view() : null;
    }

    Motion.Hand hand(boolean main) {
        if (!active || frame == null) return null;
        return main ? frame.mainHand() : frame.offHand();
    }

    boolean draw(Minecraft mc, GuiGraphics graphics) {
        if (!active || failed || reader==null || mc.options.hideGui) return false;
        try {
            if (!reader.seek(time) || !reader.hasData()) return false;
            if (uploaded != reader.revision()) upload();
            var window = mc.getWindow();
            float canvasW = (float)((double)window.getWidth() / window.getGuiScale());
            float canvasH = (float)((double)window.getHeight() / window.getGuiScale());
            UiRect rect = UiRect.fit(width, height, canvasW, canvasH);
            // Menus record only the UI. The replay's own world shows through, blurred like the live menu.
            if (reader.blur() > 0 && mc.options.getMenuBackgroundBlurriness() >= 1) {
                try { graphics.blurBeforeThisStratum(); }
                catch (IllegalStateException alreadyBlurred) { /* a real screen already asked for it */ }
            }
            // 0.6.5 to 0.6.7 stored paused menus as whole game images. Do not expose a
            // moving replay in the margins of such a frozen, fitted screen.
            if (rect.x() >= 0.5f || rect.y() >= 0.5f) {
                if (opacityRevision != reader.revision()) {
                    opaque = UiRect.opaque(reader.pixels());
                    opacityRevision = reader.revision();
                }
                if (opaque) graphics.fill(0, 0, (int)Math.ceil(canvasW), (int)Math.ceil(canvasH), 0xff000000);
            }
            // Extend just the menu shade, never the hotbar, inventory slots or cursor.
            if ((rect.x() > 0 || rect.y() > 0) && UiRect.hasBackdrop(reader.pixels(), width)) {
                int top = UiRect.argb(reader.pixels(), 0, height - 1, width);
                int bottom = UiRect.argb(reader.pixels(), 0, 0, width);
                if (rect.y() > 0) {
                    graphics.fill(0, 0, (int)Math.ceil(canvasW), (int)Math.ceil(rect.y()), top);
                    graphics.fill(0, (int)Math.floor(rect.y() + rect.height()), (int)Math.ceil(canvasW), (int)Math.ceil(canvasH), bottom);
                }
                if (rect.x() > 0) {
                    graphics.fill(0, 0, (int)Math.ceil(rect.x()), (int)Math.ceil(canvasH), top);
                    graphics.fill((int)Math.floor(rect.x() + rect.width()), 0, (int)Math.ceil(canvasW), (int)Math.ceil(canvasH), top);
                }
            }
            ui.draw(graphics, rect.x(), rect.y(), rect.width(), rect.height());
            if (FlashbackPov.settings.cursor) {
                var pointer = frame == null ? null : frame.pointer();
                var legacy = reader.cursor(time);
                if (pointer == null && legacy != null) pointer = new Motion.Pointer(legacy, 0, reader.width(), reader.height());
                if (pointer != null) drawPointer(graphics, pointer, rect);
            }
            return true;
        } catch (IOException | RuntimeException e) {
            failed = true;
            FlashbackPov.LOG.warn("Invalid POV track, falling back to the Flashback HUD", e);
            close();
            return false;
        }
    }

    private void upload() {
        boolean resized = width != reader.width() || height != reader.height();
        width = reader.width();
        height = reader.height();
        ui.ensure(width, height);
        byte[] pixels = reader.pixels();
        int first = resized ? 0 : reader.firstRow(), rows = resized ? height : reader.endRow() - first;
        if (rows <= 0) return;
        ui.write(pixels, first, rows, true);
        uploaded = reader.revision();
    }

    private void drawPointer(GuiGraphics graphics, Motion.Pointer pointer, UiRect rect) {
        if (pointer.shape() != cursorId) {
            cursorId = pointer.shape();
            shape = null;
            try {
                if (cursorId > 0) shape = CursorShape.load(root, cursorId);
                if (shape == null && Platform.isWindows()) shape = WindowsCursor.read(WindowsCursor.current(false));
            } catch (IOException | LinkageError | RuntimeException e) {
                FlashbackPov.LOG.warn("Cursor shape unavailable", e);
            }
            if (shape != null) {
                cursorImage.ensure(shape.width(), shape.height());
                cursorImage.write(shape.rgba(), 0, shape.height(), false);
            }
        }
        if (shape == null) {
            drawCursor(graphics, pointer.position(), rect);
            return;
        }
        float scale = Math.min(rect.width() / pointer.width(), rect.height() / pointer.height());
        cursorImage.draw(graphics, rect.mapX(pointer.position().x()) - shape.hotX()*scale,
                rect.mapY(pointer.position().y()) - shape.hotY()*scale, shape.width()*scale, shape.height()*scale);
    }

    private static final String[] ARROW = {
            "#", "##", "#.#", "#..#", "#...#", "#....#", "#.....#", "#......#",
            "#.......#", "#....####", "#..#.#", "#.# #.#", "##  #.#", "     ##"
    };

    private static void drawCursor(GuiGraphics graphics, Track.Cursor cursor, UiRect rect) {
        var pose = graphics.pose();
        pose.pushMatrix();
        float unit = rect.height() / 360;
        pose.translate(rect.mapX(cursor.x()), rect.mapY(cursor.y()));
        pose.scale(unit, unit);
        for (int y = 0; y < ARROW.length; y++) {
            for (int x = 0; x < ARROW[y].length(); x++) {
                char pixel = ARROW[y].charAt(x);
                if (pixel != ' ') graphics.fill(x, y, x + 1, y + 1, pixel == '#' ? 0xFF151515 : 0xFFFFFFFF);
            }
        }
        pose.popMatrix();
    }

    void close() {
        cursorImage.release();
        ui.release();
        try { if (reader!=null) reader.close(); }
        catch (IOException e) { FlashbackPov.LOG.debug("Closing POV track", e); }
    }
}
