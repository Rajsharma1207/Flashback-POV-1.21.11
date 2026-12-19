package dev.tatutoriku.flashbackpov;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.combo_options.RecordingControlsLocation;
import com.moulberry.flashback.record.Recorder;
import com.moulberry.flashback.screen.BottomTextWidget;
import com.moulberry.flashback.screen.select_replay.SelectReplayScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.List;

import static dev.tatutoriku.flashbackpov.PovSettingsScreen.text;

public final class PovControls {
    public static boolean handleRecordingButton(Button button) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof PauseScreen pause) || !pause.showsPauseMenu()
                || !FlashbackPov.settings.keepPause || Flashback.isInReplay()
                || !(button.getMessage().getContents() instanceof TranslatableContents t)) return false;
        switch (t.getKey()) {
            case "flashback.recording_controls.start" -> Flashback.startRecordingReplay();
            case "flashback.recording_controls.finish" -> Flashback.finishRecordingReplay();
            case "flashback.recording_controls.pause" -> Flashback.pauseRecordingReplay(true);
            case "flashback.recording_controls.unpause" -> Flashback.pauseRecordingReplay(false);
            default -> { return false; }
        }
        if (mc.screen == pause) mc.setScreen(new PauseScreen(true));
        return true;
    }

    static void addButtons(Minecraft client, Screen screen, int width, int height, List<AbstractWidget> widgets) {
        if (screen instanceof SelectReplayScreen) {
            if (find(widgets, "flashback_pov.settings") != null) return;
            addReplaySettings(client, screen, widgets);
            return;
        }

        Recorder recorder = Flashback.RECORDER;
        if (!(screen instanceof PauseScreen pause) || !pause.showsPauseMenu() || Flashback.isInReplay()) return;
        if (PovExtension.instance!=null && PovExtension.instance.controls(client,widgets,width,height)) return;
        if (recorder==null || FlashbackPov.settings.start == PovSettings.Start.OFF) return;
        var layout = Flashback.getConfig().recordingControls.controlsLocation;
        if (layout == RecordingControlsLocation.HIDDEN) return;
        var finish = find(widgets, "flashback.recording_controls.finish");
        var cancel = find(widgets, "flashback.recording_controls.cancel");
        if (finish == null || cancel == null || find(widgets, "flashback_pov.start") != null
                || find(widgets, "flashback_pov.stop") != null) return;

        boolean running = PovRecording.active(recorder);
        var label = text(running ? "stop" : "start");
        Button.OnPress toggle = b -> {
            if (Flashback.RECORDER == recorder) PovRecording.set(recorder, !PovRecording.active(recorder));
            client.setScreen(FlashbackPov.settings.keepPause ? new PauseScreen(true) : null);
        };
        Button button;
        if (layout == RecordingControlsLocation.BELOW) {
            // Large GUI scales can push the last Flashback row below the window.
            int shift = Math.clamp(cancel.getBottom() + 4 - height, 0, 16);
            if (shift > 0) {
                for (var w : widgets) {
                    if (w instanceof BottomTextWidget || w.getMessage().getContents() instanceof TranslatableContents t
                            && t.getKey().startsWith("flashback.recording_controls.")) w.setY(w.getY() - shift);
                }
            }
            // Share the full-width Finish row, keeping the existing pause/cancel row in view.
            int half = (finish.getWidth() - 8) / 2;
            finish.setWidth(half);
            finish.setTooltip(Tooltip.create(finish.getMessage()));
            button = Button.builder(label, toggle).bounds(finish.getRight() + 8, finish.getY(), half, 20).build();
        } else {
            int x = cancel.getX(), y = cancel.getBottom() + 4;
            if (y + 20 > height || occupied(widgets, x, y, 20)) {
                x += layout == RecordingControlsLocation.RIGHT ? 24 : -24;
                y = cancel.getY();
            }
            button = new CameraButton(x, y, label, toggle, running);
        }
        button.setTooltip(Tooltip.create(label));
        widgets.add(button);
    }

    private static void addReplaySettings(Minecraft client, Screen screen, List<AbstractWidget> widgets) {
        var open = find(widgets, "flashback.select_replay.open");
        var options = find(widgets, "flashback.flashback_options");
        var edit = find(widgets, "selectWorld.edit");
        var delete = find(widgets, "selectWorld.delete");
        if (open == null || options == null || edit == null || delete == null) return;

        // Match Edit / Delete / Back without taking space reserved by other addons.
        int gap = delete.getX() - edit.getRight();
        int right = options.getRight();
        int column = (right - open.getX() - 2 * gap) / 3;
        open.setWidth(column);
        options.setX(open.getRight() + gap);
        options.setWidth(right - column - gap - options.getX());
        widgets.add(Button.builder(text("settings"), b -> client.setScreen(new PovSettingsScreen(screen)))
                .bounds(right - column, options.getY(), column, options.getHeight()).build());
    }

    static boolean occupied(List<AbstractWidget> widgets, int x, int y, int width) {
        for (var w : widgets) {
            if (w.visible && x < w.getRight() && x + width > w.getX() && y < w.getBottom() && y + 20 > w.getY()) return true;
        }
        return false;
    }

    static Button find(List<AbstractWidget> widgets, String key) {
        for (var w : widgets) {
            if (w instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) return b;
        }
        return null;
    }

    private static final class CameraButton extends Button {
        private final boolean running;
        CameraButton(int x, int y, Component label, OnPress action, boolean running) {
            super(x, y, 20, 20, label, action, DEFAULT_NARRATION);
            this.running = running;
        }

        @Override protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float partial) {
            renderDefaultSprite(g);
            int x = getX() + 10, y = getY() + 10;
            // A first-person viewfinder enclosing record / stop, in the same 20 px slot as Flashback.
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sy = -1; sy <= 1; sy += 2) {
                    g.fill(x + sx*7, y + sy*7, x + sx*3, y + sy*5, 0xFFFFFFFF);
                    g.fill(x + sx*7, y + sy*7, x + sx*5, y + sy*3, 0xFFFFFFFF);
                }
            }
            if (running) {
                g.fill(x-4, y-4, x+4, y+4, 0xFF631519);
                g.fill(x-3, y-3, x+3, y+3, 0xFFFF5358);
            } else {
                g.fill(x-2, y-4, x+2, y+4, 0xFF134727);
                g.fill(x-4, y-2, x+4, y+2, 0xFF134727);
                g.fill(x-2, y-3, x+2, y+3, 0xFF64FF94);
                g.fill(x-3, y-2, x+3, y+2, 0xFF64FF94);
            }
        }
    }
}
