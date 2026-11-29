package dev.obsidian;

import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ObsidianClient implements ClientModInitializer {

    public static final Logger LOGGER = LoggerFactory.getLogger(Obsidian.NAME);

    @Override
    public void onInitializeClient() {
        LOGGER.info("{} loaded", Obsidian.NAME);
        dev.obsidian.client.DevHooks.register();
    }
}
