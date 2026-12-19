package dev.tatutoriku.flashbackpov;

import com.moulberry.flashback.Flashback;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

final class PovSettingsScreen extends Screen {
    private final Screen parent;
    private PovSettings draft = FlashbackPov.settings.copy();
    private int left, top;
    private boolean saveFailed;
    private Button cursor, pausedMenus, interpolate;

    PovSettingsScreen(Screen parent) {
        super(text("title"));
        this.parent = parent;
    }

    static Component text(String key, Object... args) {
        return Component.translatable("flashback_pov." + key, args);
    }

    @Override protected void init() {
        left = width / 2 - 152;
        top = Math.max(2, (height - 238) / 2);
        addRenderableWidget(Button.builder(startLabel(), b -> {
            var modes = PovSettings.Start.values();
            draft.start = modes[(draft.start.ordinal() + 1) % modes.length];
            b.setMessage(startLabel());
        }).bounds(left, top + 37, 304, 20).tooltip(Tooltip.create(text("mode.tip"))).build());
        toggle("keep_pause", 1, 132, () -> draft.keepPause, value -> draft.keepPause = value);

        var fps = new AbstractSliderButton(left, top + 61, 150, 20, text("fps", draft.uiFps),
                (draft.uiFps - PovSettings.MIN_FPS) / (double)(PovSettings.MAX_FPS - PovSettings.MIN_FPS)) {
            @Override protected void applyValue() {
                draft.uiFps = PovSettings.MIN_FPS + (int)Math.round(value * (PovSettings.MAX_FPS - PovSettings.MIN_FPS));
            }
            @Override protected void updateMessage() { setMessage(text("fps", draft.uiFps)); }
        };
        fps.setTooltip(Tooltip.create(text("fps.tip")));
        addRenderableWidget(fps);
        toggle("screens", 0, 109, () -> draft.screens, value -> draft.screens = value);
        toggle("camera", 1, 85, () -> draft.camera, value -> draft.camera = value);
        cursor = toggle("cursor", 1, 109, () -> draft.cursor, value -> draft.cursor = value);
        var motion = new AbstractSliderButton(left, top+85, 150, 20, text("motion_fps",draft.motionFps),
                (draft.motionFps-PovSettings.MIN_FPS)/(240.0-PovSettings.MIN_FPS)) {
            @Override protected void applyValue() {
                draft.motionFps=PovSettings.MIN_FPS+(int)Math.round(value*(240-PovSettings.MIN_FPS));
            }
            @Override protected void updateMessage() { setMessage(text("motion_fps",draft.motionFps)); }
        };
        motion.setTooltip(Tooltip.create(text("motion_fps.tip")));
        addRenderableWidget(motion);
        addRenderableWidget(Button.builder(text("quality",draft.quality.height), b->{
            var choices=PovSettings.Quality.values();
            draft.quality=choices[(draft.quality.ordinal()+1)%choices.length];
            b.setMessage(text("quality",draft.quality.height));
        }).bounds(left+154,top+61,150,20).tooltip(Tooltip.create(text("quality.tip"))).build());
        pausedMenus = toggle("paused_menus", 0, 132, () -> draft.pausedMenus, value -> draft.pausedMenus = value);
        toggle("playback", 0, 171, () -> draft.playback, value -> draft.playback = value);
        interpolate = toggle("interpolate", 1, 171, () -> draft.interpolateLook, value -> draft.interpolateLook = value);
        updateAvailability();
        addRenderableWidget(Button.builder(text("reset"), b -> {
            draft = new PovSettings();
            saveFailed = false;
            rebuildWidgets();
        }).bounds(left, top + 211, 98, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(left + 103, top + 211, 98, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> save())
                .bounds(left + 206, top + 211, 98, 20).build());
    }

    private Component startLabel() {
        return text("mode", text("mode." + draft.start.name().toLowerCase(Locale.ROOT)));
    }

    private Button toggle(String key, int column, int offset, BooleanSupplier get, Consumer<Boolean> set) {
        return addRenderableWidget(Button.builder(label(key, get.getAsBoolean()), b -> {
            set.accept(!get.getAsBoolean());
            b.setMessage(label(key, get.getAsBoolean()));
            updateAvailability();
        }).bounds(left + column * 154, top + offset, 150, 20).tooltip(Tooltip.create(text(key + ".tip"))).build());
    }

    private Component label(String key, boolean value) {
        return text(key, value ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    private void updateAvailability() {
        cursor.active = pausedMenus.active = draft.screens;
        interpolate.active = draft.playback && draft.camera;
    }

    private void save() {
        try {
            draft.save(FlashbackPov.CONFIG);
        } catch (IOException | IllegalArgumentException e) {
            FlashbackPov.LOG.error("Could not save POV settings", e);
            saveFailed = true;
            return;
        }
        if (draft.start == PovSettings.Start.OFF) PovRecording.set(Flashback.RECORDER, false);
        FlashbackPov.settings = draft.copy();
        onClose();
    }

    @Override public void onClose() { minecraft.setScreen(parent); }

    private void section(GuiGraphics g, String name, int y) {
        var heading = text(name);
        g.drawString(font, heading, left + 1, y, 0xFFA8E5FF);
        g.fill(left + font.width(heading) + 9, y + 4, left + 304, y + 5, 0x70FFFFFF);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        g.drawCenteredString(font, title, width / 2, top + 3, 0xFFFFFFFF);
        section(g, "recording", top + 23);
        section(g, "replay", top + 158);
        g.drawCenteredString(font, text(saveFailed ? "save_error" : "privacy"), width / 2, top + 197,
                saveFailed ? 0xFFFF8888 : 0xFFFFD692);
    }
}
