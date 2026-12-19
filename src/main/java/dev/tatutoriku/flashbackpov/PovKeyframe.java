package dev.tatutoriku.flashbackpov;

import com.google.gson.JsonObject;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import net.minecraft.client.resources.language.I18n;

import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

public final class PovKeyframe extends Keyframe {
    public static final Type TYPE = new Type();
    public static final String ID = "flashback_pov";
    // Flashback serializes history entries using the concrete runtime class.
    private final String type = ID;
    private UUID target;
    public static final UUID SELF = new UUID(0,0);
    void select(UUID id) { target=id; }

    public PovKeyframe(UUID target) {
        this.target = target;
        interpolationType(InterpolationType.HOLD);
    }

    public UUID target() { return target; }
    @Override public KeyframeType<?> keyframeType() { return TYPE; }
    @Override public PovKeyframe copy() { return new PovKeyframe(target); }

    public JsonObject json() {
        var json = new JsonObject();
        json.addProperty("type", type);
        json.addProperty("target", target.toString());
        return json;
    }

    // The renderer resolves identity at draw time, also when scrubbing a paused scene.
    @Override public KeyframeChange createChange() { return null; }
    @Override public KeyframeChange createSmoothInterpolatedChange(Keyframe a, Keyframe b, Keyframe c,
            float t0, float t1, float t2, float t3, float amount) { return null; }
    @Override public KeyframeChange createHermiteInterpolatedChange(Map<Float, Keyframe> frames, float tick) { return null; }

    @Override public void renderEditKeyframe(Consumer<Consumer<Keyframe>> update) {
        if (PovExtension.instance!=null) PovExtension.instance.edit(this,update);
    }

    public static final class Type implements KeyframeType<PovKeyframe> {
        @Override public String id() { return ID; }
        @Override public String name() { return I18n.get("flashback_pov.keyframe"); }
        @Override public String icon() { return "\ue8f4"; }
        @Override public boolean allowChangingInterpolationType() { return false; }
        @Override public boolean neverApplyLastKeyframe() { return true; }
        @Override public Class<? extends KeyframeChange> keyframeChangeType() { return null; }
        @Override public PovKeyframe createDirect() {
            return PovExtension.instance==null ? new PovKeyframe(SELF) : null;
        }
        @Override public KeyframeCreatePopup<PovKeyframe> createPopup() {
            return PovExtension.instance==null ? null : PovExtension.instance.popup();
        }
    }
}
