package dev.tatutoriku.flashbackpov;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;

final class PovSettings implements Cloneable {
    static final int MIN_FPS = 20, MAX_FPS = 120, DEFAULT_FPS = 60;
    enum Start { MANUAL, AUTO, OFF }
    Start start = Start.MANUAL;
    boolean screens = true, pausedMenus = true, cursor = true, camera = true, playback = true, interpolateLook, keepPause = true;
    int uiFps = DEFAULT_FPS, motionFps = DEFAULT_FPS;
    enum Quality {
        LOW(540), MEDIUM(720), FULL_HD(1080), HIGH(1440);
        final int height;
        Quality(int height) { this.height=height; }
        double scale(int w,int h) {
            double limit=Math.min(Math.min(1.0,8192.0/w), (double)height/h);
            return Math.min(limit,Math.sqrt((double)dev.tatutoriku.flashbackpov.track.Track.MAX_PIXELS / ((long)w*h)));
        }
    }
    Quality quality = Quality.FULL_HD;

    static PovSettings load(Path file) throws IOException {
        var settings = new PovSettings();
        if (Files.notExists(file)) {
            settings.save(file);
            return settings;
        }
        var properties = read(file);
        if (!flag(properties, "record", true)) settings.start = Start.OFF;
        else if (flag(properties, "autoStart", false)) settings.start = Start.AUTO;
        settings.screens = flag(properties, "screens", true);
        settings.pausedMenus = flag(properties, "pausedMenus", true);
        settings.cursor = flag(properties, "cursor", true);
        settings.camera = flag(properties, "camera", true);
        settings.keepPause = flag(properties, "keepPause", true);
        settings.playback = flag(properties, "playback", true);
        settings.interpolateLook = flag(properties, "interpolateLook", false);
        try {
            settings.uiFps = Math.clamp(Integer.parseInt(properties.getProperty("uiFps", "60").trim()), MIN_FPS, MAX_FPS);
        } catch (NumberFormatException ignored) {
            settings.uiFps = DEFAULT_FPS;
        }
        try {
            settings.motionFps=Math.clamp(Integer.parseInt(properties.getProperty("motionFps","60").trim()),MIN_FPS,240);
        } catch (NumberFormatException ignored) {}
        for (var q:Quality.values()) if (Integer.toString(q.height).equals(properties.getProperty("uiHeight"))) settings.quality=q;
        return settings;
    }

    private static Properties read(Path file) throws IOException {
        var properties = new Properties();
        try (var input = Files.newInputStream(file)) { properties.load(input); }
        return properties;
    }

    private static boolean flag(Properties props, String key, boolean fallback) {
        return Boolean.parseBoolean(props.getProperty(key, Boolean.toString(fallback)).trim());
    }

    // Every field is a primitive or an enum, so a shallow copy is complete when fields are added.
    PovSettings copy() {
        try { return (PovSettings)clone(); }
        catch (CloneNotSupportedException e) { throw new AssertionError(e); }
    }

    void save(Path file) throws IOException {
        Properties props = Files.exists(file) ? read(file) : new Properties();
        props.setProperty("record", Boolean.toString(start != Start.OFF));
        props.setProperty("autoStart", Boolean.toString(start == Start.AUTO));
        props.setProperty("screens", Boolean.toString(screens));
        props.setProperty("pausedMenus", Boolean.toString(pausedMenus));
        props.setProperty("cursor", Boolean.toString(cursor));
        props.setProperty("camera", Boolean.toString(camera));
        props.setProperty("keepPause", Boolean.toString(keepPause));
        props.setProperty("playback", Boolean.toString(playback));
        props.setProperty("interpolateLook", Boolean.toString(interpolateLook));
        props.setProperty("uiFps", Integer.toString(uiFps));
        props.setProperty("motionFps",Integer.toString(motionFps));
        props.setProperty("uiHeight",Integer.toString(quality.height));
        Path tmp = Files.createTempFile(file.toAbsolutePath().getParent(), "flashback-pov-", ".tmp");
        try {
            try (var output = Files.newOutputStream(tmp)) {
                props.store(output, "Visible text including chat and coordinates may be recorded in replay ZIPs.");
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
