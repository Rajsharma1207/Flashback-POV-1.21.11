package dev.tatutoriku.flashbackpov.track;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipOutputStream;
import static org.junit.jupiter.api.Assertions.*;

class TrackTest {
    @TempDir Path root;

    @Test void roundTripReplayArchiveAndSeekInBothDirections() throws IOException {
        var writer = new Track.Writer(root);
        var expected = new ArrayList<byte[]>();
        Random random = new Random(102);
        byte[] image = new byte[0];
        for (int i = 0; i < 131; i++) {
            int width = i < 53 ? 37 : 101;
            if (width * 7 * 4 != image.length) image = new byte[width * 7 * 4];
            if (i % 3 == 0) random.nextBytes(image);
            if (i % 5 == 0) Arrays.fill(image, (byte)0);
            image[image.length - 1] = (byte)i;
            expected.add(image.clone());
            writer.append(i, width, 7, image, null);
        }
        Path zip = root.resolve("test.zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(zip))) {
            Track.include(root, out);
        }
        try (var fs = FileSystems.newFileSystem(zip); var reader = new Track.Reader(fs.getPath("/"))) {
            for (int tick : new int[]{0, 1, 13, 39, 40, 41, 52, 53, 54, 130, 121, 40, 42, 38, 0}) {
                assertTrue(reader.seek(tick + 0.9));
                assertArrayEquals(expected.get(tick), reader.pixels());
                assertEquals(tick < 53 ? 37 : 101, reader.width());
            }
        }
    }

    @Test void pausedBackgroundSurvivesSeekingAndClearsOnResume() throws IOException {
        var writer = new Track.Writer(root);
        byte[] hud = {0, 0, 0, 0, 12, 20, 7, (byte)255};
        byte[] paused = {14, 18, 25, (byte)255, 12, 20, 7, (byte)255};
        writer.append(38, 2, 1, hud, null);
        writer.append(39, 2, 1, paused, null);
        writer.append(40.25, 2, 1, paused, null);
        writer.append(41, 2, 1, hud, null);
        try (var reader = new Track.Reader(root)) {
            for (double t : new double[]{38, 39, 40, 40.9, 41, 40.5, 38.5}) {
                assertTrue(reader.seek(t));
                assertArrayEquals(t >= 39 && t < 41 ? paused : hud, reader.pixels());
            }
        }
    }

    @Test void menuBlurIsStoredPerFrameAndSurvivesSeeking() throws IOException {
        var writer = new Track.Writer(root);
        byte[] hud = {0, 0, 0, 0, 12, 20, 7, (byte)255};
        writer.append(38, 2, 1, hud, null);
        // Opening a menu can blur the world before the UI itself changes.
        writer.append(39, 2, 1, hud, null, .01f);
        writer.append(40.5, 2, 1, hud, Track.Cursor.at(1, 1, 2, 2), .01f);
        writer.append(42, 2, 1, hud, null);
        try (var reader = new Track.Reader(root)) {
            for (double t : new double[]{38, 39, 40, 40.9, 41.9, 42, 39.5, 38.5}) {
                assertTrue(reader.seek(t));
                assertEquals(t >= 39 && t < 42 ? .01f : 0f, reader.blur(), "at " + t);
                assertArrayEquals(hud, reader.pixels());
            }
        }
        assertThrows(IOException.class, () -> writer.append(43, 2, 1, hud, null, Track.MAX_BLUR * 2));
        assertThrows(IOException.class, () -> writer.append(44, 2, 1, hud, null, Float.NaN));
    }

    @Test void readVersionTwoWithoutBlur() throws IOException {
        Path file = Files.createDirectories(root.resolve("flashback_pov")).resolve("0.bin");
        var delta = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(new java.util.zip.DeflaterOutputStream(delta))) {
            out.writeInt(0);
            out.write(new byte[]{1, 2, 3, 4});
            out.writeInt(-1);
        }
        try (var out = new DataOutputStream(Files.newOutputStream(file))) {
            out.writeInt(0x504F5602);
            out.writeDouble(1.5);
            out.writeShort(1);
            out.writeShort(1);
            out.writeBoolean(true);
            out.writeFloat(.25f);
            out.writeFloat(.75f);
            out.writeInt(delta.size());
            delta.writeTo(out);
        }
        try (var reader = new Track.Reader(root)) {
            assertTrue(reader.seek(2));
            assertArrayEquals(new byte[]{1, 2, 3, 4}, reader.pixels());
            assertEquals(new Track.Cursor(.25f, .75f), reader.cursor(2));
            assertEquals(0, reader.blur());
        }
    }

    @Test void visibleCursorInterpolatesWhileStaticImageStaysCached() throws IOException {
        var writer = new Track.Writer(root);
        byte[] pixels = {0, 1, 2, 3};
        writer.append(1, 1, 1, pixels, Track.Cursor.at(25, 10, 100, 80));
        writer.append(2, 1, 1, pixels, Track.Cursor.at(150, 140, 200, 160));
        writer.append(3, 1, 1, pixels, null);
        try (var reader = new Track.Reader(root)) {
            assertTrue(reader.seek(1.5));
            assertEquals(new Track.Cursor(.5f,.5f), reader.cursor(1.5));
            long revision = reader.revision();
            assertTrue(reader.seek(2.9));
            assertEquals(new Track.Cursor(.75f,.875f), reader.cursor(2.9));
            assertTrue(reader.seek(3));
            assertNull(reader.cursor(3));
            assertEquals(revision, reader.revision());
        }
        assertNull(Track.Cursor.at(-1, 10, 100, 80));
        assertNull(Track.Cursor.at(1, 1, 0, 0));
        assertNull(Track.Cursor.at(Double.NaN, 2, 5, 5));
    }

    @Test void staticHudIsWrittenOncePerSegment() throws IOException {
        var writer=new Track.Writer(root);
        byte[] image={1,2,3,4};
        writer.append(0,1,1,image,null);
        Path file=root.resolve("flashback_pov/0.bin");
        long length=Files.size(file);
        for (int i=1;i<240;i++) writer.append(i/3.0,1,1,image,null);
        assertEquals(length,Files.size(file));
        try (var reader=new Track.Reader(root)) {
            for (int tick:new int[]{0,39,40,79,1}) {
                assertTrue(reader.seek(tick));
                assertArrayEquals(image,reader.pixels());
            }
        }
    }

    @Test void missingOrTruncatedTrack() throws IOException {
        try (var reader = new Track.Reader(root)) {
            assertFalse(reader.seek(0));
            assertFalse(reader.seek(40));
        }
        var writer = new Track.Writer(root);
        writer.append(2, 1, 1, new byte[]{4,3,2,1}, null);
        Path file = root.resolve("flashback_pov/0.bin");
        try (var channel = Files.newByteChannel(file, StandardOpenOption.WRITE)) {
            channel.truncate(Files.size(file) - 1);
        }
        try (var reader = new Track.Reader(root)) {
            assertThrows(IOException.class, () -> reader.seek(2));
        }
    }

    @Test void seamlessStartAndBoundaryWithSkippedRenderTick() throws IOException {
        var writer = new Track.Writer(root);
        byte[] a = {1, 2, 3, 4}, b = {4, 3, 2, 1};
        writer.append(1, 1, 1, a, null);
        writer.append(39, 1, 1, a, new Track.Cursor(0, 0));
        writer.append(40, 1, 1, b, new Track.Cursor(.5f, .5f));
        writer.append(79, 1, 1, b, null);
        writer.append(81, 1, 1, a, null);
        try (var reader = new Track.Reader(root)) {
            assertTrue(reader.seek(0));
            assertArrayEquals(a, reader.pixels());
            assertTrue(reader.seek(39.5));
            assertEquals(new Track.Cursor(.25f, .25f), reader.cursor(39.5));
            assertTrue(reader.seek(80));
            assertArrayEquals(b, reader.pixels());
            assertTrue(reader.seek(81));
            assertArrayEquals(a, reader.pixels());
        }
    }

    @Test void rejectOversizedImagesBeforeAllocation() throws IOException {
        Path file = Files.createDirectories(root.resolve("flashback_pov")).resolve("0.bin");
        try (var out = new DataOutputStream(Files.newOutputStream(file))) {
            out.writeInt(0x504F5601);
            out.writeByte(0);
            out.writeShort(8192);
            out.writeShort(8192);
        }
        try (var reader = new Track.Reader(root)) {
            assertThrows(IOException.class, () -> reader.seek(0));
        }
    }
}
