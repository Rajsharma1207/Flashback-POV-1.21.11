package dev.tatutoriku.flashbackpov;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;

public final class FlashbackPov {
    static final Logger LOG = LoggerFactory.getLogger("Flashback POV");
    static Path CONFIG;
    static PovSettings settings = new PovSettings();

    static void initialize(Path configDir) {
        CONFIG = configDir.resolve("flashback-pov.properties");
        com.moulberry.flashback.keyframe.KeyframeRegistry.register(PovKeyframe.TYPE);
        try {
            settings = PovSettings.load(CONFIG);
        } catch (IOException | IllegalArgumentException e) {
            settings.start = PovSettings.Start.OFF;
            LOG.error("Could not load POV settings, disabling capture", e);
        }
        LOG.info("Flashback POV ready (start={}, uiFps={})", settings.start, settings.uiFps);
    }
}
