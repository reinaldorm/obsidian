package dev.obsidian.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.types.CameraKeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.KeyframeTrack;
import dev.obsidian.client.parent.ParentEditing;
import dev.obsidian.client.parent.ParentKeyframes;
import dev.obsidian.client.parent.ParentTimeline;
import dev.obsidian.ui.ImColors;
import dev.obsidian.ui.Palette;
import imgui.moulberry90.ImDrawList;
import imgui.moulberry90.ImGui;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Null parenting in the Timeline's track list (PR N2 of {@code docs/null-parenting-plan.md}): null and parented-camera
 * icons, names and tooltips; nulls drawn like enabled tracks with an inactive enable toggle; parenting items at the end
 * of the track menu; "Null" in the add-element list. Slices anchor each wrap to the strings Flashback uses right
 * around it.
 */
@Mixin(value = TimelineWindow.class, remap = false)
public abstract class MixinTimelineParenting {

    @Shadow private static EditorState editorState;
    @Shadow private static EditorScene editorScene;

    @Shadow
    private static void upgradeToSceneWrite() {
        throw new AssertionError();
    }

    // ------------------------------------------------------------------ track header

    @WrapOperation(method = "renderKeyframeElements", at = @At(value = "INVOKE",
        target = "Lcom/moulberry/flashback/keyframe/KeyframeType;icon()Ljava/lang/String;"))
    private static String obsidian$parentIcon(KeyframeType<?> type, Operation<String> original,
                                              @Local(name = "keyframeTrack") KeyframeTrack track) {
        return ParentTimeline.icon(track, original.call(type));
    }

    @WrapOperation(method = "renderKeyframeElements", at = @At(value = "INVOKE",
        target = "Lcom/moulberry/flashback/keyframe/KeyframeType;name()Ljava/lang/String;", ordinal = 0))
    private static String obsidian$nullName(KeyframeType<?> type, Operation<String> original,
                                            @Local(name = "keyframeTrack") KeyframeTrack track) {
        return ParentTimeline.name(track, original.call(type));
    }

    @WrapOperation(method = "renderKeyframeElements",
        at = @At(value = "FIELD", target = "Lcom/moulberry/flashback/state/KeyframeTrack;enabled:Z", opcode = Opcodes.GETFIELD),
        slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=##TrackName"),
            to = @At(value = "CONSTANT", args = "stringValue=##TrackOptions")))
    private static boolean obsidian$nullNameColour(KeyframeTrack track, Operation<Boolean> original) {
        return ParentTimeline.drawnEnabled(track, original.call(track));
    }

    // The first click check after the name text: the name is the last item here, so it can have a tooltip.
    @WrapOperation(method = "renderKeyframeElements",
        at = @At(value = "INVOKE", target = "Limgui/moulberry90/ImGui;isItemClicked(I)Z", ordinal = 0),
        slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=##TrackName"),
            to = @At(value = "CONSTANT", args = "stringValue=##TrackOptions")))
    private static boolean obsidian$nameTooltip(int button, Operation<Boolean> original,
                                                @Local(name = "keyframeTrack") KeyframeTrack track) {
        if (editorScene != null) {
            ParentTimeline.nameTooltip(editorScene.keyframeTracks, track);
        }
        return original.call(button);
    }

    // Enable toggle: a null never drives the camera, so its toggle is inactive and explains why.
    @WrapOperation(method = "renderKeyframeElements",
        at = @At(value = "INVOKE", target = "Limgui/moulberry90/ImGui;isItemHovered(I)Z"),
        slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=##ToggleEnabled"),
            to = @At(value = "CONSTANT", args = "stringValue=##Add")))
    private static boolean obsidian$nullToggleInactive(int flags, Operation<Boolean> original,
                                                       @Local(name = "keyframeTrack") KeyframeTrack track) {
        return !ParentKeyframes.isNull(track) && original.call(flags);
    }

    @WrapOperation(method = "renderKeyframeElements",
        at = @At(value = "INVOKE", target = "Limgui/moulberry90/ImDrawList;addText(FFILjava/lang/String;)V"),
        slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=##ToggleEnabled"),
            to = @At(value = "CONSTANT", args = "stringValue=##Add")))
    private static void obsidian$nullToggleMuted(ImDrawList drawList, float x, float y, int colour, String text,
                                                 Operation<Void> original, @Local(name = "keyframeTrack") KeyframeTrack track) {
        original.call(drawList, x, y, ParentKeyframes.isNull(track) ? ImColors.abgr(Palette.TEXT_MUTED) : colour, text);
    }

    @WrapOperation(method = "renderKeyframeElements",
        at = @At(value = "INVOKE", target = "Lcom/moulberry/flashback/editor/ui/ImGuiHelper;tooltip(Ljava/lang/String;)V"),
        slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=##ToggleEnabled"),
            to = @At(value = "CONSTANT", args = "stringValue=##Add")))
    private static void obsidian$nullToggleTooltip(String text, Operation<Void> original,
                                                   @Local(name = "keyframeTrack") KeyframeTrack track) {
        original.call(ParentTimeline.toggleTooltip(track, text));
    }

    // ------------------------------------------------------------------ track menu

    @WrapOperation(method = "renderKeyframeElements",
        at = @At(value = "INVOKE", target = "Limgui/moulberry90/ImGui;endPopup()V", ordinal = 0),
        slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=flashback.clear_keyframes"),
            to = @At(value = "CONSTANT", args = "stringValue=##SetTrackColour")))
    private static void obsidian$trackMenu(Operation<Void> original, @Local(name = "trackIndex") int trackIndex) {
        ParentTimeline.Choice choice = editorScene == null ? null : ParentTimeline.trackMenu(editorScene.keyframeTracks, trackIndex);
        original.call();
        if (choice != null) {
            upgradeToSceneWrite();
            EditorSceneHistoryEntry entry = choice.entry(editorScene);
            if (entry != null) {
                editorScene.push(entry);
                choice.after(editorScene);
                editorState.markDirty();
            }
        }
    }

    // ------------------------------------------------------------------ add element

    // The only popup end after the add-element list's track loop.
    @WrapOperation(method = "renderKeyframeElements",
        at = @At(value = "INVOKE", target = "Limgui/moulberry90/ImGui;endPopup()V"),
        slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=flashback.create_named_track")))
    private static void obsidian$addNull(Operation<Void> original, @Local(argsOnly = true, ordinal = 0) int cursorTicks) {
        if (ParentTimeline.addNullItem() && editorScene != null) {
            upgradeToSceneWrite();
            Keyframe view = CameraKeyframeType.INSTANCE.createDirect();
            if (view instanceof CameraKeyframe camera) {
                int index = editorScene.keyframeTracks.size();
                editorScene.push(ParentEditing.addNullEntry(editorScene, cursorTicks, camera));
                ParentEditing.nameNull(editorScene, index);
                editorState.markDirty();
            }
            ImGui.closeCurrentPopup();
        }
        original.call();
    }

    // ------------------------------------------------------------------ keyframes

    // Nulls' keyframes are drawn at full strength although the track is disabled for Flashback.
    @WrapOperation(method = "renderKeyframes",
        at = @At(value = "FIELD", target = "Lcom/moulberry/flashback/state/KeyframeTrack;enabled:Z", opcode = Opcodes.GETFIELD))
    private static boolean obsidian$nullKeyframesEnabled(KeyframeTrack track, Operation<Boolean> original) {
        return ParentTimeline.drawnEnabled(track, original.call(track));
    }
}
