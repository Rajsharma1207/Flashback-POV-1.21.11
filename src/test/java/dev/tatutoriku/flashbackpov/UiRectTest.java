package dev.tatutoriku.flashbackpov;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UiRectTest {
    @Test void onlyFullFramesHideTheWorldOutsideTheRecording() {
        var pixels = new byte[4 * 9];
        assertFalse(UiRect.opaque(pixels));
        for (int i = 3; i < pixels.length; i += 4) pixels[i] = (byte)255;
        assertTrue(UiRect.opaque(pixels));
        pixels[19] = (byte)254;
        assertFalse(UiRect.opaque(pixels));
    }

    @Test void extendOnlyMatchingShadedCorners() {
        var pixels = new byte[3 * 3 * 4];
        assertFalse(UiRect.hasBackdrop(pixels, 3));
        for (int i = 3; i < pixels.length; i += 4) pixels[i] = (byte)180;
        assertTrue(UiRect.hasBackdrop(pixels, 3));
        pixels[3] = pixels[11] = (byte)200;
        assertTrue(UiRect.hasBackdrop(pixels, 3));
        pixels[8] = 50;
        assertFalse(UiRect.hasBackdrop(pixels, 3));
    }

    @Test void wideSourceKeepsCrosshairCentered() {
        var r = UiRect.fit(1920, 1080, 800, 600);
        assertEquals(new UiRect(0,75,800,450), r);
        assertEquals(400, r.mapX(.5f));
        assertEquals(300, r.mapY(.5f));
    }

    @Test void narrowSourceAndSameAspect() {
        assertEquals(new UiRect(160,0,960,720), UiRect.fit(800,600,1280,720));
        assertEquals(new UiRect(0,0,640,360), UiRect.fit(1920,1080,640,360));
    }
}
