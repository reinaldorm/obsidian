package dev.obsidian;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModMetadataTest {

    private static String resource(String name) throws IOException {
        try (InputStream in = ModMetadataTest.class.getClassLoader().getResourceAsStream(name)) {
            assertNotNull(in, name + " missing from resources");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void modIdMatchesFabricModJson() throws IOException {
        assertTrue(resource("fabric.mod.json").contains("\"id\": \"" + Obsidian.MOD_ID + "\""));
    }

    @Test
    void declaresFlashbackDependency() throws IOException {
        assertTrue(resource("fabric.mod.json").contains("\"flashback\""));
    }
}
