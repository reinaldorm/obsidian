package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = EditorScene.class, remap = false)
public interface EditorSceneAccessor {

    @Accessor("history")
    EditorSceneHistory obsidian$getHistory();
}
