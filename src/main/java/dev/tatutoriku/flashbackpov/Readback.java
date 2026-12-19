package dev.tatutoriku.flashbackpov;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Semaphore;
import static org.lwjgl.opengl.GL32.*;

/** Issue pixel reads into GPU buffers. Copy a completed read only after its fence signals. */
final class Readback implements AutoCloseable {
    private static final class Slot {
        int id = glGenBuffers();
        long fence;
        int bytes, w, h;
        double time;
        float blur;
    }

    private final ArrayDeque<Slot> pending = new ArrayDeque<>();
    private final ArrayDeque<Slot> free = new ArrayDeque<>();
    private final ArrayBlockingQueue<byte[]> pool = new ArrayBlockingQueue<>(3);
    private final Semaphore copies = new Semaphore(3);
    private final Capture owner;

    Readback(Capture owner) {
        this.owner = owner;
    }

    boolean full() { return pending.size() >= 3; }

    /** Frame buffer object backing a GPU texture, so it can be read through plain OpenGL. */
    static int fbo(GpuTexture texture) {
        var access = ((GlDevice) RenderSystem.getDevice()).directStateAccess();
        return ((GlTexture) texture).getFbo(access, null);
    }

    /** Start reading the colour of {@code source}. Bottom-up premultiplied RGBA, like the recorded track. */
    void issue(double time, int width, int height, float blur, GpuTexture source) {
        var slot = free.isEmpty() ? new Slot() : free.removeFirst();
        int oldRead = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, fbo(source));
        int old = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        int alignment = glGetInteger(GL_PACK_ALIGNMENT);
        int row = glGetInteger(GL_PACK_ROW_LENGTH);
        int skipRows = glGetInteger(GL_PACK_SKIP_ROWS);
        int skipPixels = glGetInteger(GL_PACK_SKIP_PIXELS);
        try {
            glPixelStorei(GL_PACK_ALIGNMENT, 1);
            glPixelStorei(GL_PACK_ROW_LENGTH, 0);
            glPixelStorei(GL_PACK_SKIP_ROWS, 0);
            glPixelStorei(GL_PACK_SKIP_PIXELS, 0);
            glBindBuffer(GL_PIXEL_PACK_BUFFER, slot.id);
            int bytes = width * height * 4;
            if (slot.bytes != bytes) glBufferData(GL_PIXEL_PACK_BUFFER, bytes, GL_STREAM_READ);
            slot.bytes = bytes;
            slot.w = width;
            slot.h = height;
            slot.time = time;
            slot.blur = blur;
            glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            slot.fence = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
            pending.addLast(slot);
        } finally {
            glPixelStorei(GL_PACK_ALIGNMENT, alignment);
            glPixelStorei(GL_PACK_ROW_LENGTH, row);
            glPixelStorei(GL_PACK_SKIP_ROWS, skipRows);
            glPixelStorei(GL_PACK_SKIP_PIXELS, skipPixels);
            glBindBuffer(GL_PIXEL_PACK_BUFFER, old);
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, oldRead);
        }
    }

    void drain(boolean finish) {
        while (!pending.isEmpty()) {
            var slot = pending.getFirst();
            if (!finish) {
                int status = glClientWaitSync(slot.fence, 0, 0);
                if (status == GL_TIMEOUT_EXPIRED) return;
                if (status == GL_WAIT_FAILED) throw new IllegalStateException("POV fence failed");
                if (!copies.tryAcquire()) return;
            }
            pending.removeFirst();
            glDeleteSync(slot.fence);
            free.addLast(slot);
            int old = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
            try {
                glBindBuffer(GL_PIXEL_PACK_BUFFER, slot.id);
                ByteBuffer mapped = glMapBufferRange(GL_PIXEL_PACK_BUFFER, 0, slot.bytes, GL_MAP_READ_BIT);
                if (mapped == null) throw new IllegalStateException("POV buffer unavailable");
                byte[] spare = pool.poll();
                byte[] pixels = spare != null && spare.length == slot.bytes ? spare : new byte[slot.bytes];
                mapped.get(pixels);
                if (!glUnmapBuffer(GL_PIXEL_PACK_BUFFER)) throw new IllegalStateException("POV buffer lost");
                owner.submit(slot.time, slot.w, slot.h, pixels, slot.blur, () -> {
                    pool.offer(pixels);
                    if (!finish) copies.release();
                });
            } catch (RuntimeException e) {
                if (!finish) copies.release();
                throw e;
            } finally {
                glBindBuffer(GL_PIXEL_PACK_BUFFER, old);
            }
        }
    }

    @Override public void close() {
        for (var slot : pending) {
            glDeleteSync(slot.fence);
            glDeleteBuffers(slot.id);
        }
        for (var slot : free) glDeleteBuffers(slot.id);
        free.clear();
        pending.clear();
    }
}
