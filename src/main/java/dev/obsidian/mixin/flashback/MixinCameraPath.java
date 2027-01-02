package dev.obsidian.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.KeyframeTrack;
import com.moulberry.flashback.visuals.CameraPath;
import dev.obsidian.client.parent.NullMarkers;
import net.minecraft.client.Camera;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.TreeMap;

/**
 * Null parenting in Flashback's camera path preview (PR N2 of {@code docs/null-parenting-plan.md}): nulls are drawn in
 * the world, and a parented camera's path covers its null's keyframes too (it plays over both spans). The path itself
 * is already the parented one, since Flashback samples it through the keyframe evaluation.
 */
@Mixin(value = CameraPath.class, remap = false)
public abstract class MixinCameraPath {

    @Inject(method = "renderCameraPath", at = @At("HEAD"))
    private static void obsidian$drawNulls(PoseStack poseStack, Camera camera, ReplayServer replayServer, CallbackInfo ci) {
        NullMarkers.render(poseStack, camera, replayServer.getEditorState());
    }

    @WrapOperation(method = "createCameraPathArgs", at = @At(value = "FIELD",
        target = "Lcom/moulberry/flashback/state/KeyframeTrack;keyframesByTick:Ljava/util/TreeMap;", opcode = Opcodes.GETFIELD))
    private static TreeMap<Integer, Keyframe> obsidian$parentedPathTicks(KeyframeTrack track, Operation<TreeMap<Integer, Keyframe>> original,
                                                                          @Local(argsOnly = true) EditorScene scene) {
        original.call(track);
        return NullMarkers.pathTicks(scene, track);
    }
}
