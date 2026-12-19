package dev.tatutoriku.flashbackpov.track;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecordingRangesTest {
    @TempDir Path dir;

    @Test void stopAndRestartSurviveArchiveAndReverseSeek() throws IOException {
        assertTrue(RecordingRanges.load(dir).endAt(12) > 0);
        for (double t : new double[]{4.25, 10.5, 10.5, 11, 43.5}) RecordingRanges.mark(dir, t);
        var zip = dir.resolve("test.zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(zip))) { Track.include(dir, out); }
        try (var fs = FileSystems.newFileSystem(zip)) {
            var ranges = RecordingRanges.load(fs.getPath("/"));
            assertEquals(Double.POSITIVE_INFINITY, ranges.endAt(50));
            assertEquals(-1, ranges.endAt(43.49));
            assertEquals(-1, ranges.endAt(11));
            assertEquals(11, ranges.endAt(10.5));
            assertEquals(10.5, ranges.endAt(4.25));
            assertEquals(-1, ranges.endAt(4.24));
        }
    }

    @Test void worldPausesAreIndependentOfTheCameraAndSeekable() throws IOException {
        assertEquals(-1, RecordingRanges.worldPauses(dir).endAt(0));
        RecordingRanges.mark(dir, 20);
        for (int t : new int[]{0, 8, 12, 17, 30}) RecordingRanges.markWorldPause(dir, t);
        var zip = dir.resolve("paused.zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(zip))) { Track.include(dir, out); }
        try (var fs = FileSystems.newFileSystem(zip)) {
            var root = fs.getPath("/");
            var pauses = RecordingRanges.worldPauses(root);
            assertEquals(Double.POSITIVE_INFINITY, pauses.endAt(31));
            assertEquals(-1, pauses.endAt(17));
            assertEquals(17, pauses.endAt(12));
            assertEquals(-1, pauses.endAt(8));
            assertEquals(8, pauses.endAt(7.99));
            assertEquals(8, pauses.endAt(0));
            assertEquals(-1, RecordingRanges.load(root).endAt(7));
        }
    }

    @Test void initialSnapshotDoesNotFillLaterGaps() throws IOException {
        for (double t:new double[]{1.52,7,12}) RecordingRanges.mark(dir,t);
        var ranges=RecordingRanges.load(dir);
        assertEquals(1.52,ranges.playbackTime(0));
        assertEquals(7,ranges.endAt(ranges.playbackTime(0)));
        assertEquals(-1,ranges.endAt(ranges.playbackTime(10)));
    }

    @Test void noInterpolationAcrossShortPause() throws IOException {
        var a = new Motion.Pointer(new Track.Cursor(.1f, .2f), 1, 640, 360);
        var b = new Motion.Pointer(new Track.Cursor(.8f, .8f), 1, 640, 360);
        Motion.append(dir, List.of(new Motion.Frame(2, null, a), new Motion.Frame(3, null, b)));
        assertEquals(a, new Motion.Reader(dir).at(2.4, false, 2.5).pointer());
    }

    @Test void resumeDoesNotSeedOldScreenIntoGap() throws IOException {
        var writer = new Track.Writer(dir);
        writer.append(10, 1, 1, new byte[]{1,2,3,4}, null);
        writer.beginRange();
        writer.append(52, 1, 1, new byte[]{4,3,2,1}, null);
        try (var reader = new Track.Reader(dir)) {
            assertFalse(reader.seek(49));
            assertTrue(reader.seek(52));
            assertEquals(4, reader.pixels()[0]);
            assertTrue(reader.seek(10));
            assertEquals(1, reader.pixels()[0]);
        }
    }

    @Test void invalidRangeOrderIsRejected() throws IOException {
        RecordingRanges.mark(dir, 15);
        RecordingRanges.mark(dir, 8);
        assertThrows(IOException.class, () -> RecordingRanges.load(dir));
    }
}
