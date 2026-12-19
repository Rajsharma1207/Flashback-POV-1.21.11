package dev.tatutoriku.flashbackpov.track;

import java.io.*;
import java.nio.file.*;
import java.util.TreeMap;

/** Physical framebuffer dimensions before the UI quality limit, indexed by replay time. */
public final class ScreenSizes {
    private static final int MAGIC = 0x50565301;
    private static final int MAX_CHANGES = 65536;
    private final TreeMap<Double,Size> changes = new TreeMap<>();

    public record Size(int width, int height) {
        public int videoWidth() { return width + (width & 1); }
        public int videoHeight() { return height + (height & 1); }
        boolean valid() {
            return width>=16 && height>=16 && width<=16384 && height<=16384
                    && (long)videoWidth()*videoHeight()<=8192L*4320;
        }
    }

    private static Path path(Path root) { return root.resolve(Track.DIRECTORY).resolve("screen.bin"); }

    public static void append(Path root, double time, Size size) throws IOException {
        if (!size.valid()) return;
        Path file=path(root);
        Files.createDirectories(file.getParent());
        boolean first=Files.notExists(file);
        if (!first && Files.size(file)>=4L+16L*MAX_CHANGES) return;
        try (var out=new DataOutputStream(Files.newOutputStream(file,StandardOpenOption.CREATE,StandardOpenOption.APPEND))) {
            if (first) out.writeInt(MAGIC);
            out.writeDouble(time);
            out.writeInt(size.width());
            out.writeInt(size.height());
        }
    }

    public static ScreenSizes load(Path root) throws IOException {
        var sizes=new ScreenSizes();
        Path file=path(root);
        if (!Files.exists(file)) return sizes;
        long length=Files.size(file)-4;
        if (length<0 || length%16!=0 || length>16L*MAX_CHANGES) throw new IOException("Invalid screen track length");
        try (var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt()!=MAGIC) throw new IOException("Invalid screen track version");
            for (long i=0;i<length;i+=16) {
                double tick=in.readDouble();
                var size=new Size(in.readInt(),in.readInt());
                if (!Double.isFinite(tick) || tick<0 || !size.valid()) throw new IOException("Invalid screen size");
                sizes.changes.put(tick,size);
            }
        }
        return sizes;
    }

    public Size at(double tick) {
        if (changes.isEmpty()) return null;
        var entry=changes.floorEntry(tick);
        return (entry==null ? changes.firstEntry() : entry).getValue();
    }
}
