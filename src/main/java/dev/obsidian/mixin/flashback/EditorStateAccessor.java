package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.RealTimeMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The speed (real-time) mapping playback uses, so the Graph Editor samples curves exactly like playback. */
@Mixin(value = EditorState.class, remap = false)
public interface EditorStateAccessor {

    @Accessor("realTimeMapping")
    RealTimeMapping obsidian$getRealTimeMapping();
}
