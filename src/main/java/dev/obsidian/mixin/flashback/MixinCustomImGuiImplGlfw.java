package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.ui.CustomImGuiImplGlfw;
import com.moulberry.flashback.editor.ui.ReplayUI;
import com.moulberry.flashback.playback.ReplayServer;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ctrl+Space (Cmd+Space on macOS) plays/pauses the replay. Flashback sends Space to the game (it flies the editor
 * camera up), so it never reaches ImGui; catch the combination here, before Flashback routes the key, and swallow
 * it so the camera doesn't move. Text fields keep their normal behaviour.
 */
@Mixin(value = CustomImGuiImplGlfw.class, remap = false)
public abstract class MixinCustomImGuiImplGlfw {

    @Unique
    private static boolean obsidian$swallowedSpace;

    @Inject(method = "keyCallback", at = @At("HEAD"), cancellable = true)
    private void obsidian$playPauseShortcut(long windowId, int key, int scancode, int action, int mods, CallbackInfo ci) {
        if (key != GLFW.GLFW_KEY_SPACE) {
            return;
        }
        if (action == GLFW.GLFW_RELEASE) {
            if (obsidian$swallowedSpace) {
                obsidian$swallowedSpace = false;
                ci.cancel();
            }
            return;
        }
        int modifier = Minecraft.ON_OSX ? GLFW.GLFW_MOD_SUPER : GLFW.GLFW_MOD_CONTROL;
        if ((mods & modifier) == 0 || ReplayUI.getIO().getWantTextInput()) {
            return;
        }
        ci.cancel();
        if (action == GLFW.GLFW_PRESS) {
            obsidian$swallowedSpace = true;
            ReplayServer server = Flashback.getReplayServer();
            if (server != null) {
                TimelineWindowInvoker.obsidian$togglePaused(server);
            }
        }
    }
}
