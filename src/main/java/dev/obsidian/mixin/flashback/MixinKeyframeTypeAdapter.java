package dev.obsidian.mixin.flashback;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.moulberry.flashback.keyframe.Keyframe;
import dev.obsidian.client.channel.ChannelKeyframes;
import dev.obsidian.client.curve.CurveKeyframes;
import dev.obsidian.client.parent.ParentKeyframes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Type;

/**
 * Saves and loads a keyframe's custom curve as an extra {@code "obsidian_ease"} property next to Flashback's own
 * {@code "interpolation_type"}. This adapter handles every keyframe in editor states, undo history and the
 * copy/paste clipboard. Stock Flashback ignores the extra property.
 */
@Mixin(value = Keyframe.TypeAdapter.class, remap = false)
public abstract class MixinKeyframeTypeAdapter {

    @Inject(method = "serialize(Lcom/moulberry/flashback/keyframe/Keyframe;Ljava/lang/reflect/Type;Lcom/google/gson/JsonSerializationContext;)Lcom/google/gson/JsonElement;",
        at = @At("RETURN"))
    private void obsidian$writeEase(Keyframe src, Type type, JsonSerializationContext context,
                                    CallbackInfoReturnable<JsonElement> cir) {
        if (cir.getReturnValue() instanceof JsonObject json) {
            CurveKeyframes.write(src, json);
            ChannelKeyframes.write(src, json);
            ParentKeyframes.write(src, json);
        }
    }

    @Inject(method = "deserialize(Lcom/google/gson/JsonElement;Ljava/lang/reflect/Type;Lcom/google/gson/JsonDeserializationContext;)Lcom/moulberry/flashback/keyframe/Keyframe;",
        at = @At("RETURN"))
    private void obsidian$readEase(JsonElement json, Type type, JsonDeserializationContext context,
                                   CallbackInfoReturnable<Keyframe> cir) {
        if (cir.getReturnValue() != null) {
            CurveKeyframes.read(cir.getReturnValue(), json);
            ChannelKeyframes.read(cir.getReturnValue(), json);
            ParentKeyframes.read(cir.getReturnValue(), json);
        }
    }
}
