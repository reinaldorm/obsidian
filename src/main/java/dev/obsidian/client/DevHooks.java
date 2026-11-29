package dev.obsidian.client;

import com.moulberry.flashback.screen.select_replay.SelectReplayScreen;
import dev.obsidian.ObsidianClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/**
 * Development-only automation for screenshotting UI in a headless client. Does nothing unless the
 * {@code OBSIDIAN_DEV_SCREEN} environment variable is set, which only happens in local runClient sessions.
 *
 * <ul>
 *   <li>{@code OBSIDIAN_DEV_SCREEN=replays}: open the replay browser from the title screen (through Flashback's
 *       own screen, so the replacement mixin is exercised).</li>
 *   <li>{@code OBSIDIAN_DEV_DOWN=n}: press the down arrow {@code n} times once it has loaded.</li>
 * </ul>
 */
public final class DevHooks {

    private DevHooks() {
    }

    public static void register() {
        String screen = System.getenv("OBSIDIAN_DEV_SCREEN");
        if (!"replays".equals(screen)) {
            return;
        }
        int presses = parseInt(System.getenv("OBSIDIAN_DEV_DOWN"));
        ObsidianClient.LOGGER.info("Dev hook active: opening replay browser");

        int[] ticks = {-1};
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (ticks[0] < 0) {
                if (client.screen instanceof TitleScreen title) {
                    client.setScreen(new SelectReplayScreen(title));
                    ObsidianClient.LOGGER.info("Dev hook: replay browser opened");
                    ticks[0] = 0;
                }
                return;
            }
            ticks[0]++;
            if (ticks[0] == 40 && client.screen != null) {
                for (int i = 0; i < presses; i++) {
                    client.screen.keyPressed(GLFW.GLFW_KEY_DOWN, 0, 0);
                }
            }
        });
    }

    private static int parseInt(String value) {
        try {
            return value == null ? 0 : Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
