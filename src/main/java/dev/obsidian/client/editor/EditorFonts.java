package dev.obsidian.client.editor;

import dev.obsidian.ObsidianClient;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * Supplies Sora to Flashback's editor in place of Inter, for languages Sora can render (Latin and Latin Extended).
 * Cyrillic and Vietnamese UIs keep Flashback's Inter.
 */
public final class EditorFonts {

    private static final String SORA_RESOURCE = "/assets/obsidian/imgui/sora-medium.ttf";
    private static byte[] sora;

    private EditorFonts() {
    }

    public static boolean supportsLanguage(String languageCode) {
        if (languageCode == null) {
            return true;
        }
        String code = languageCode.toLowerCase(Locale.ROOT);
        return !(code.startsWith("ru") || code.startsWith("uk") || code.startsWith("bg") || code.startsWith("be")
            || code.startsWith("sr") || code.startsWith("mk") || code.startsWith("kk") || code.startsWith("vi")
            || code.startsWith("el"));
    }

    /** Sora Medium bytes, or null if the bundled file can't be read (Flashback then keeps Inter). */
    public static synchronized byte[] sora() {
        if (sora == null) {
            try (InputStream in = EditorFonts.class.getResourceAsStream(SORA_RESOURCE)) {
                if (in != null) {
                    sora = in.readAllBytes();
                }
            } catch (IOException e) {
                ObsidianClient.LOGGER.error("Could not read editor font", e);
            }
        }
        return sora;
    }
}
