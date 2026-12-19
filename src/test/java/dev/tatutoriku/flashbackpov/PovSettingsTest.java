package dev.tatutoriku.flashbackpov;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class PovSettingsTest {
    @TempDir Path dir;

    @Test void pausedMenusAreIndependentOfKeepingThePauseScreenOpen() throws IOException {
        var file = dir.resolve("pause.properties");
        Files.writeString(file, "screens=true\nkeepPause=false\n");
        var settings = PovSettings.load(file);
        assertTrue(settings.pausedMenus);
        var draft = settings.copy();
        draft.pausedMenus = false;
        draft.keepPause = true;
        assertTrue(settings.pausedMenus);
        draft.save(file);
        var saved = PovSettings.load(file).copy();
        assertFalse(saved.pausedMenus);
        assertTrue(saved.keepPause);
        assertTrue(saved.screens);
    }

    @Test void qualityAndMotionAreIndependent() throws IOException {
        var path=dir.resolve("quality.properties");
        var defaults=PovSettings.load(path);
        assertEquals(60,defaults.motionFps);
        assertEquals(1080,defaults.quality.height);
        assertEquals(1,defaults.quality.scale(1280,720));
        assertEquals(0.5,defaults.quality.scale(3840,2160));
        var changed=defaults.copy();
        changed.motionFps=144;
        changed.quality=PovSettings.Quality.MEDIUM;
        changed.save(path);
        var read=PovSettings.load(path);
        assertEquals(720,read.quality.height);
        assertEquals(144,read.motionFps);
        assertEquals(60,read.uiFps);
        Files.writeString(path,"motionFps=5000\nuiHeight=-1");
        assertEquals(240,PovSettings.load(path).motionFps);
        assertEquals(1080,PovSettings.load(path).quality.height);
    }

    @Test void newSettingsAndCancelKeepManual60() throws IOException {
        var file = dir.resolve("test.properties");
        var live = PovSettings.load(file);
        var draft = live.copy();
        assertTrue(draft.keepPause);
        draft.keepPause = false;
        assertTrue(live.keepPause);
        draft.start = PovSettings.Start.AUTO;
        draft.uiFps = 120;
        assertEquals(60, live.uiFps);
        assertEquals(PovSettings.Start.MANUAL, live.start);
        assertEquals(60, PovSettings.load(file).uiFps);
        draft.save(file);
        assertFalse(PovSettings.load(file).keepPause);
        assertEquals(120, PovSettings.load(file).uiFps);
        assertEquals(PovSettings.Start.AUTO, PovSettings.load(file).start);
    }

    @Test void preserveUserChoicesAndHandleInvalidFps() throws IOException {
        var file = dir.resolve("old.properties");
        Files.writeString(file,"record=false\nuiFps=bad\ncursor=false\nscreens=false\nother=keep\n");
        var settings = PovSettings.load(file);
        assertEquals(PovSettings.Start.OFF, settings.start);
        assertFalse(settings.cursor);
        assertFalse(settings.screens);
        assertEquals(60, settings.uiFps);
        settings.save(file);
        assertTrue(Files.readString(file).contains("other=keep"));
    }
}
