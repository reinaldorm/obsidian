package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.editor.SelectedKeyframes;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** Read access to the timeline's keyframe selection (for the graph editor, which renders outside the timeline). */
@Mixin(value = TimelineWindow.class, remap = false)
public interface TimelineWindowAccessor {

    @Accessor("selectedKeyframesList")
    static List<SelectedKeyframes> obsidian$getSelected() {
        throw new AssertionError();
    }
}
