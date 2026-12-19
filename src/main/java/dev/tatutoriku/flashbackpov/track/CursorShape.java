package dev.tatutoriku.flashbackpov.track;

import java.io.*;
import java.nio.file.*;

/** Top-down premultiplied RGBA, with the actual OS click hotspot in cursor pixels. */
public record CursorShape(int width, int height, int hotX, int hotY, byte[] rgba) {
    private static final int MAGIC = 0x43555201;

    public CursorShape {
        if (width < 1 || height < 1 || width > 256 || height > 256 || hotX < 0 || hotY < 0
                || hotX >= width || hotY >= height || rgba.length != 4 * width * height)
            throw new IllegalArgumentException("Invalid cursor shape");
    }

    private static Path file(Path root, int id) {
        return root.resolve(Track.DIRECTORY).resolve("cursor_" + id + ".bin");
    }

    public void save(Path root, int id) throws IOException {
        Path file = file(root, id);
        Files.createDirectories(file.getParent());
        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))) {
            out.writeInt(MAGIC);
            out.writeShort(width); out.writeShort(height);
            out.writeShort(hotX); out.writeShort(hotY);
            out.write(rgba);
        }
    }

    public static CursorShape load(Path root, int id) throws IOException {
        Path file = file(root, id);
        if (!Files.exists(file)) return null;
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != MAGIC) throw new IOException("Invalid cursor format");
            int w = in.readUnsignedShort(), h = in.readUnsignedShort();
            int x = in.readUnsignedShort(), y = in.readUnsignedShort();
            if (w < 1 || h < 1 || w > 256 || h > 256 || x >= w || y >= h) throw new IOException("Invalid cursor size");
            byte[] rgba = new byte[w * h * 4];
            in.readFully(rgba);
            return new CursorShape(w, h, x, y, rgba);
        }
    }
}
