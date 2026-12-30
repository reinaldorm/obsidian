package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.playback.ReplayServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Calls Flashback's private play/pause toggle (restarts from the beginning at the end, closes pause screens). */
@Mixin(value = TimelineWindow.class, remap = false)
public interface TimelineWindowInvoker {

    @Invoker("togglePaused")
    static void obsidian$togglePaused(ReplayServer replayServer) {
        throw new AssertionError();
    }
}
