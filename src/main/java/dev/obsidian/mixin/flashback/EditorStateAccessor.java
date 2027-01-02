package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.RealTimeMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * The speed (real-time) mapping playback uses, so the Graph Editor samples curves exactly like playback; the scene a
 * state plays (null parenting looks up a camera's null there).
 */
@Mixin(value = EditorState.class, remap = false)
public interface EditorStateAccessor {

    @Accessor("realTimeMapping")
    RealTimeMapping obsidian$getRealTimeMapping();

    @Invoker("currentScene")
    EditorScene obsidian$currentScene();
}
