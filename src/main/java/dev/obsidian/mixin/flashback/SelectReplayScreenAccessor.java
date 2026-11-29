package dev.obsidian.mixin.flashback;

import com.moulberry.flashback.screen.select_replay.SelectReplayScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = SelectReplayScreen.class, remap = false)
public interface SelectReplayScreenAccessor {

    @Accessor("lastScreen")
    Screen obsidian$getLastScreen();
}
