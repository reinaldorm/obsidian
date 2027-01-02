package dev.obsidian.mixin.flashback;

import com.google.gson.Gson;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.moulberry.flashback.editor.SelectedKeyframes;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.state.EditorScene;
import dev.obsidian.client.editor.HistoryBatch;
import dev.obsidian.client.parent.ParentKeyframes;
import imgui.moulberry90.ImGui;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Timeline clipboard additions: Ctrl+X (Cmd+X on macOS) cuts the selected keyframes (Flashback's copy, then its
 * delete, which is one undo step), and a paste becomes a single undo step instead of one per pasted track.
 * Flashback only calls this method when no popup is open and no text field is focused.
 */
@Mixin(value = TimelineWindow.class, remap = false)
public abstract class MixinTimelineClipboard {

    @Shadow private static EditorScene editorScene;
    @Shadow @Final private static List<SelectedKeyframes> selectedKeyframesList;

    @Shadow
    private static void performCopy(int totalTicks, boolean relativePosition, boolean relativeYaw, boolean relativePitch) {
        throw new AssertionError();
    }

    @Shadow
    private static void removeAllSelectedKeyframes() {
        throw new AssertionError();
    }

    @Inject(method = "handleKeyPresses", at = @At("HEAD"))
    private static void obsidian$cut(ReplayServer replayServer, int cursorTicks, int totalTicks, CallbackInfo ci) {
        boolean modifier = Minecraft.ON_OSX
            ? ImGui.isKeyDown(GLFW.GLFW_KEY_LEFT_SUPER) || ImGui.isKeyDown(GLFW.GLFW_KEY_RIGHT_SUPER)
            : ImGui.isKeyDown(GLFW.GLFW_KEY_LEFT_CONTROL) || ImGui.isKeyDown(GLFW.GLFW_KEY_RIGHT_CONTROL);
        if (modifier && ImGui.isKeyPressed(GLFW.GLFW_KEY_X, false) && !selectedKeyframesList.isEmpty()) {
            performCopy(totalTicks, false, false, false);
            removeAllSelectedKeyframes();
        }
    }

    // The only Gson parse in this method is the clipboard read that starts a paste.
    @WrapOperation(method = "handleKeyPresses", at = @At(value = "INVOKE",
        target = "Lcom/google/gson/Gson;fromJson(Ljava/lang/String;Ljava/lang/Class;)Ljava/lang/Object;"))
    private static Object obsidian$beginPasteBatch(Gson gson, String json, Class<?> type, Operation<Object> original) {
        HistoryBatch.begin();
        // Pasted keyframes become plain keyframes of the track they land on (see ParentKeyframes).
        return ParentKeyframes.readingClipboard(() -> original.call(gson, json, type));
    }

    @Inject(method = "handleKeyPresses", at = @At("RETURN"))
    private static void obsidian$endPasteBatch(ReplayServer replayServer, int cursorTicks, int totalTicks, CallbackInfo ci) {
        HistoryBatch.end(editorScene);
    }
}
