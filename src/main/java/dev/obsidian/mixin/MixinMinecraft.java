package dev.obsidian.mixin;

import com.moulberry.flashback.screen.select_replay.SelectReplayScreen;
import dev.obsidian.client.screen.ReplayBrowserScreen;
import dev.obsidian.mixin.flashback.SelectReplayScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Swaps Flashback's replay selection screen for Obsidian's redesigned browser wherever Flashback opens it
 * (title screen button, editor menu), keeping the same parent screen and folder.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen obsidian$replaceReplayScreen(Screen screen) {
        if (screen instanceof SelectReplayScreen flashbackScreen) {
            Screen parent = ((SelectReplayScreenAccessor) flashbackScreen).obsidian$getLastScreen();
            return new ReplayBrowserScreen(parent, flashbackScreen.path);
        }
        return screen;
    }
}
