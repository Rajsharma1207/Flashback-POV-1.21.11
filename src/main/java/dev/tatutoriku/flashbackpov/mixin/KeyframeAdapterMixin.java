package dev.tatutoriku.flashbackpov.mixin;

import com.google.gson.*;
import com.moulberry.flashback.keyframe.Keyframe;
import dev.tatutoriku.flashbackpov.PovKeyframe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.lang.reflect.Type;
import java.util.UUID;

@Mixin(value = Keyframe.TypeAdapter.class, remap = false)
abstract class KeyframeAdapterMixin {
    @Inject(method = "serialize(Lcom/moulberry/flashback/keyframe/Keyframe;Ljava/lang/reflect/Type;Lcom/google/gson/JsonSerializationContext;)Lcom/google/gson/JsonElement;", at = @At("HEAD"), cancellable = true)
    private void pov$serialize(Keyframe key, Type type, JsonSerializationContext context, CallbackInfoReturnable<JsonElement> cir) {
        if (key instanceof PovKeyframe pov) cir.setReturnValue(pov.json());
    }

    @Inject(method = "deserialize(Lcom/google/gson/JsonElement;Ljava/lang/reflect/Type;Lcom/google/gson/JsonDeserializationContext;)Lcom/moulberry/flashback/keyframe/Keyframe;", at = @At("HEAD"), cancellable = true)
    private void pov$deserialize(JsonElement element, Type type, JsonDeserializationContext context, CallbackInfoReturnable<Keyframe> cir) {
        JsonObject obj = element.getAsJsonObject();
        if (obj.has("type") && PovKeyframe.ID.equals(obj.get("type").getAsString()))
            cir.setReturnValue(new PovKeyframe(UUID.fromString(obj.get("target").getAsString())));
    }
}
