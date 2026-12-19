package dev.tatutoriku.flashbackpov.track;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class MotionTest {
    @TempDir Path root;

    @Test void highFrequencyUiAndDirtyRows() throws IOException {
        var writer = new Track.Writer(root);
        byte[] data = new byte[32 * 4 * 4];
        writer.append(5, 32, 4, data, null);
        data[128] = 1;
        writer.append(5.2, 32, 4, data, null);
        data[256] = 2;
        writer.append(5.4, 32, 4, data, null);
        try (var reader = new Track.Reader(root)) {
            assertTrue(reader.seek(5.1));
            assertEquals(0, reader.pixels()[128]);
            assertTrue(reader.seek(5.3));
            assertEquals(1, reader.pixels()[128]);
            assertEquals(1, reader.firstRow());
            assertEquals(2, reader.endRow());
            assertTrue(reader.seek(5.45));
            assertArrayEquals(data, reader.pixels());
            assertTrue(reader.seek(5.25));
            assertEquals(0, reader.pixels()[256]);
            assertEquals(0, reader.firstRow());
            assertEquals(4, reader.endRow());
        }
    }

    @Test void readsOldTickOnlyReplay() throws IOException {
        Path path = Files.createDirectories(root.resolve("flashback_pov")).resolve("0.bin");
        try (var out = new DataOutputStream(Files.newOutputStream(path))) {
            out.writeInt(0x504F5601);
            out.writeByte(3);
            out.writeShort(32); out.writeShort(16);
            out.writeBoolean(true);
            out.writeFloat(.3f); out.writeFloat(.6f);
            out.writeInt(0);
        }
        try (var reader = new Track.Reader(root)) {
            assertTrue(reader.seek(3.5));
            assertEquals(new Track.Cursor(.3f, .6f), reader.cursor(3.5));
            assertNull(new Motion.Reader(root).at(3.5, false));
        }
    }

    @Test void exactLookAndRecordedBobSurviveZipAndSeek() throws IOException {
        var matrix = new Matrix4f().translation(.02f, -.09f, 0).rotateZ(.04f).rotateX(-.11f);
        var a = Motion.View.capture(2, 70, 0, 179, 5, 70, matrix);
        var b = Motion.View.capture(2.5, 70, 0, -179, 35, 76, new Matrix4f());
        var p = new Motion.Pointer(new Track.Cursor(.2f,.4f), 1, 1280, 720);
        var q = new Motion.Pointer(new Track.Cursor(.6f,.4f), 1, 1280, 720);
        Motion.append(root, List.of(new Motion.Frame(39.875, a, p)));
        Motion.append(root, List.of(new Motion.Frame(40.125, b, q)));
        var icon = new CursorShape(2, 2, 1, 0, new byte[16]);
        icon.rgba()[7] = (byte)255;
        icon.save(root, 1);
        var archive = root.resolve("replay.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) { Track.include(root, zip); }
        try (var fs = FileSystems.newFileSystem(archive)) {
            var reader = new Motion.Reader(fs.getPath("/"));
            var exact = reader.at(40, false);
            assertEquals(179f, exact.view().yaw());
            assertEquals(5f, exact.view().pitch());
            assertEquals(73f, exact.view().fov());
            assertEquals(.4f, exact.pointer().position().x(), 1e-5);
            assertEquals(180f, reader.at(40, true).view().yaw());
            assertEquals(-179f, reader.at(40.125, false).view().yaw());
            assertTrue(reader.at(39.875, false).view().transform().equals(matrix, .00001f));
            var shape = CursorShape.load(fs.getPath("/"), 1);
            assertEquals(1, shape.hotX());
            assertArrayEquals(icon.rgba(), shape.rgba());
        }
    }

    @Test void noSmoothingThroughTeleportOrVisibilityChange() throws IOException {
        var a = Motion.View.capture(0, 70, 0, 0, 0, 70, new Matrix4f());
        var b = Motion.View.capture(99, 70, 0, 90, 0, 70, new Matrix4f());
        var pointer = new Motion.Pointer(new Track.Cursor(.1f,.5f), 1, 800, 600);
        Motion.append(root, List.of(new Motion.Frame(1, a, null), new Motion.Frame(1.5, b, pointer)));
        var reader = new Motion.Reader(root);
        assertEquals(0, reader.at(1.4, true).view().x());
        assertNull(reader.at(1.4, true).pointer());
        assertEquals(99, reader.at(1.5, true).view().x());
        assertEquals(pointer, reader.at(1.5, true).pointer());
    }

    @Test void sustainedHandsSurviveSegmentBoundariesReleaseAndReverseSeek() throws IOException {
        var hold = Motion.Hand.of(1f / 6, 0);
        var off = Motion.Hand.of(.25f, .75f);
        Motion.append(root, List.of(new Motion.Frame(39.75, null, null, hold, off)));
        Motion.append(root, List.of(new Motion.Frame(40.25, null, null, hold, off),
                new Motion.Frame(40.75, null, null, Motion.Hand.of(0, 0), null)));
        var reader = new Motion.Reader(root);
        assertEquals(hold, reader.at(40, false).mainHand());
        assertEquals(off, reader.at(40, false).offHand());
        assertEquals(Motion.Hand.of(0, 0), reader.at(40.75, false).mainHand());
        assertNull(reader.at(40.75, false).offHand());
        assertEquals(hold, reader.at(39.75, true).mainHand());
        assertNull(reader.at(44, true));
    }

    @Test void swingResetDoesNotProduceABackwardsStrike() throws IOException {
        Motion.append(root, List.of(new Motion.Frame(5, null, null, Motion.Hand.of(.95f, 0), null),
                new Motion.Frame(6, null, null, Motion.Hand.of(.05f, 1), null)));
        assertEquals(Motion.Hand.of(.95f, .5f), new Motion.Reader(root).at(5.5, true).mainHand());
        assertNull(Motion.Hand.of(Float.NaN, 0));
        assertNull(Motion.Hand.of(-1, 0));
        assertNull(Motion.Hand.of(0, Float.POSITIVE_INFINITY));
    }

    @Test void oldMotionHasNoHandOverride() throws IOException {
        var file = Files.createDirectories(root.resolve("flashback_pov")).resolve("motion_0.bin");
        try (var out = new DataOutputStream(Files.newOutputStream(file))) {
            out.writeInt(0x504F4D01);
            out.writeByte(2); out.writeDouble(2);
            out.writeFloat(.2f); out.writeFloat(.4f); out.writeByte(0);
            out.writeShort(1280); out.writeShort(720);
        }
        var legacy = new Motion.Reader(root).at(2, false);
        assertNotNull(legacy.pointer());
        assertNull(legacy.mainHand());
        assertNull(legacy.offHand());
    }

    @Test void invalidCursorAndMotionAreRejected() throws IOException {
        Path dir = Files.createDirectories(root.resolve("flashback_pov"));
        try (var out = new DataOutputStream(Files.newOutputStream(dir.resolve("cursor_1.bin")))) {
            out.writeInt(0x43555201);
            out.writeShort(65535); out.writeShort(65535); out.writeInt(0);
        }
        assertThrows(IOException.class, () -> CursorShape.load(root, 1));
        try (var out = new DataOutputStream(Files.newOutputStream(dir.resolve("motion_0.bin")))) {
            out.writeInt(0x504F4D01);
            out.writeByte(0); out.writeDouble(Double.NaN);
        }
        assertThrows(IOException.class, () -> new Motion.Reader(root).at(0, false));
    }
}
