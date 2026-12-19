package dev.tatutoriku.flashbackpov.track;

import java.io.*;
import java.nio.file.*;

/** Alternating inclusive starts and exclusive stops. An open final range runs to replay end. */
public final class RecordingRanges {
    private static final int MAGIC = 0x504F5201;
    private final double[] boundaries;
    public static final RecordingRanges ALL = new RecordingRanges(new double[]{0});
    public static final RecordingRanges NONE = new RecordingRanges(new double[0]);

    private RecordingRanges(double[] boundaries) { this.boundaries = boundaries; }

    private static Path path(Path root) { return root.resolve(Track.DIRECTORY).resolve("ranges.bin"); }
    private static Path pauses(Path root) { return root.resolve(Track.DIRECTORY).resolve("world_pauses.bin"); }

    public static void markWorldPause(Path root, int tick) throws IOException {
        append(pauses(root), tick);
    }

    public static RecordingRanges worldPauses(Path root) throws IOException {
        return read(pauses(root), NONE);
    }

    public static void mark(Path root, double time) throws IOException {
        append(path(root), time);
    }

    private static void append(Path file, double time) throws IOException {
        Files.createDirectories(file.getParent());
        boolean first = Files.notExists(file);
        try (var out = new DataOutputStream(Files.newOutputStream(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND))) {
            if (first) out.writeInt(MAGIC);
            out.writeDouble(time);
        }
    }

    public static RecordingRanges load(Path root) throws IOException {
        return read(path(root), ALL); // v0.1 and v0.2
    }

    private static RecordingRanges read(Path file, RecordingRanges missing) throws IOException {
        if (Files.notExists(file)) return missing;
        long length = Files.size(file) - 4;
        if (length < 0 || length > 8L * 1_000_000 || length % 8 != 0) throw new IOException("Invalid POV range length");
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != MAGIC) throw new IOException("Unknown POV range format");
            double[] points = new double[(int)length / 8];
            double last = 0;
            for (int i = 0; i < points.length; i++) {
                double time = in.readDouble();
                if (!Double.isFinite(time) || time < last) throw new IOException("Invalid POV range order");
                points[i] = last = time;
            }
            return new RecordingRanges(points);
        }
    }

    // Earlier versions started the first range at a fractional tick after the snapshot.
    public double playbackTime(double time) {
        return time >= 0 && boundaries.length>0 && boundaries[0]<=2 && time<boundaries[0] ? boundaries[0] : time;
    }

    /** Returns the active interval's exclusive end, or -1 if no POV was being recorded. */
    public double endAt(double time) {
        int low = 0, high = boundaries.length;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (boundaries[mid] <= time) low = mid + 1;
            else high = mid;
        }
        if ((low & 1) == 0) return -1;
        return low == boundaries.length ? Double.POSITIVE_INFINITY : boundaries[low];
    }
}
