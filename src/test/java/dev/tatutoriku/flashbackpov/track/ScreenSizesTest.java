package dev.tatutoriku.flashbackpov.track;

import java.io.IOException;
import java.nio.file.*;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ScreenSizesTest {
    @TempDir Path dir;

    @Test void sizesSurviveArchiveResizingAndRewind() throws IOException {
        var first=new ScreenSizes.Size(3783,2021);
        ScreenSizes.append(dir,1.25,first);
        ScreenSizes.append(dir,55,new ScreenSizes.Size(1920,1080));
        var zip=dir.resolve("replay.zip");
        try (var out=new ZipOutputStream(Files.newOutputStream(zip))) { Track.include(dir,out); }
        try (var fs=FileSystems.newFileSystem(zip)) {
            var sizes=ScreenSizes.load(fs.getPath("/"));
            assertEquals(first,sizes.at(0));
            assertEquals(3784,sizes.at(0).videoWidth());
            assertEquals(2022,sizes.at(0).videoHeight());
            assertEquals(1920,sizes.at(55).videoWidth());
            assertEquals(first,sizes.at(54.99));
        }
    }

    @Test void missingAndMalformedData() throws IOException {
        assertNull(ScreenSizes.load(dir).at(0));
        ScreenSizes.append(dir,0,new ScreenSizes.Size(Integer.MAX_VALUE,1080));
        assertNull(ScreenSizes.load(dir).at(0));
        Files.write(Files.createDirectories(dir.resolve("flashback_pov")).resolve("screen.bin"),new byte[6]);
        assertThrows(IOException.class,()->ScreenSizes.load(dir));
    }
}
