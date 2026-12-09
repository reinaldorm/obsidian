package dev.obsidian.mixin.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.moulberry.flashback.editor.SelectedKeyframes;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.EditorState;
import dev.obsidian.client.channel.ChannelEditing;
import imgui.moulberry90.ImGui;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Consumer;

/**
 * Separate channels in the Timeline's keyframe popup (PR F3 of {@code docs/channels-plan.md}): "Key all values here"
 * when a selected keyframe has only some values keyed.
 */
@Mixin(value = TimelineWindow.class, remap = false)
public abstract class MixinTimelineChannels {

    @Shadow private static EditorState editorState;
    @Shadow private static EditorScene editorScene;
    @Shadow @Final private static List<SelectedKeyframes> selectedKeyframesList;

    @Shadow
    private static void upgradeToSceneWrite() {
        throw new AssertionError();
    }

    @WrapOperation(method = "renderKeyframeOptionsPopup", at = @At(value = "INVOKE",
        target = "Lcom/moulberry/flashback/keyframe/Keyframe;renderEditKeyframe(Ljava/util/function/Consumer;)V"))
    private static void obsidian$keyAllButton(Keyframe keyframe, Consumer<Consumer<Keyframe>> update, Operation<Void> original) {
        original.call(keyframe, update);
        if (editorScene == null || !ChannelEditing.anyPartial(editorScene, selectedKeyframesList)) {
            return;
        }
        ImGui.textDisabled("Only some values are keyed here");
        if (ImGui.button("Key all values here")) {
            upgradeToSceneWrite();
            EditorSceneHistoryEntry entry = ChannelEditing.keyAllEntry(editorScene, selectedKeyframesList);
            if (entry != null) {
                editorScene.push(entry);
                editorState.markDirty();
            }
        }
        if (ImGui.isItemHovered()) {
            ImGui.setTooltip("Key every value on the selected keyframes at the value it has there.\nValues that weren't keyed get a new key, so their curve between keyframes can change shape.");
        }
    }
}
