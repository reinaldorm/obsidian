package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.state.EditorSceneHistory;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(value = EditorSceneHistory.class, remap = false)
public interface EditorSceneHistoryAccessor {

    @Accessor("entries")
    List<EditorSceneHistoryEntry> obsidian$getEntries();

    @Accessor("position")
    int obsidian$getPosition();

    @Accessor("position")
    void obsidian$setPosition(int position);
}
