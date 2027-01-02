package dev.obsidian.mixin.flashback;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.impl.AudioKeyframe;
import com.moulberry.flashback.keyframe.impl.BlockOverrideKeyframe;
import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.impl.CameraOrbitKeyframe;
import com.moulberry.flashback.keyframe.impl.CameraShakeKeyframe;
import com.moulberry.flashback.keyframe.impl.FOVKeyframe;
import com.moulberry.flashback.keyframe.impl.FreezeKeyframe;
import com.moulberry.flashback.keyframe.impl.TickrateKeyframe;
import com.moulberry.flashback.keyframe.impl.TimeOfDayKeyframe;
import com.moulberry.flashback.keyframe.impl.TimelapseKeyframe;
import com.moulberry.flashback.keyframe.impl.TrackEntityKeyframe;
import dev.obsidian.client.channel.ChannelKeyframes;
import dev.obsidian.client.curve.CurveKeyframes;
import dev.obsidian.client.parent.ParentKeyframes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Type;

/**
 * When Gson writes a map of keyframes (editor states, history), it picks each value's own type adapter
 * (e.g. {@code FOVKeyframe.TypeAdapter}) instead of the base {@code Keyframe.TypeAdapter}, so the curve must be
 * written there too. Targets the generic bridge methods ({@code serialize(Object, ...)}, {@code deserialize(...)}
 * returning Object), which have the same signature in all 11 adapters.
 */
@Mixin(value = {
    AudioKeyframe.TypeAdapter.class, BlockOverrideKeyframe.TypeAdapter.class, CameraKeyframe.TypeAdapter.class,
    CameraOrbitKeyframe.TypeAdapter.class, CameraShakeKeyframe.TypeAdapter.class, FOVKeyframe.TypeAdapter.class,
    FreezeKeyframe.TypeAdapter.class, TickrateKeyframe.TypeAdapter.class, TimeOfDayKeyframe.TypeAdapter.class,
    TimelapseKeyframe.TypeAdapter.class, TrackEntityKeyframe.TypeAdapter.class
}, remap = false)
public abstract class MixinKeyframeSubtypeAdapters {

    @Inject(method = "serialize(Ljava/lang/Object;Ljava/lang/reflect/Type;Lcom/google/gson/JsonSerializationContext;)Lcom/google/gson/JsonElement;",
        at = @At("RETURN"))
    private void obsidian$writeEase(Object src, Type type, JsonSerializationContext context, CallbackInfoReturnable<JsonElement> cir) {
        if (src instanceof Keyframe keyframe && cir.getReturnValue() instanceof JsonObject json) {
            CurveKeyframes.write(keyframe, json);
            ChannelKeyframes.write(keyframe, json);
            ParentKeyframes.write(keyframe, json);
        }
    }

    @Inject(method = "deserialize(Lcom/google/gson/JsonElement;Ljava/lang/reflect/Type;Lcom/google/gson/JsonDeserializationContext;)Ljava/lang/Object;",
        at = @At("RETURN"))
    private void obsidian$readEase(JsonElement json, Type type, JsonDeserializationContext context, CallbackInfoReturnable<Object> cir) {
        if (cir.getReturnValue() instanceof Keyframe keyframe) {
            CurveKeyframes.read(keyframe, json);
            ChannelKeyframes.read(keyframe, json);
            ParentKeyframes.read(keyframe, json);
        }
    }
}
