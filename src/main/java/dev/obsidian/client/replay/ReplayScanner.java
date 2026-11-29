package dev.obsidian.client.replay;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.moulberry.flashback.record.FlashbackMeta;
import com.moulberry.flashback.screen.ReplaySummary;
import dev.obsidian.ObsidianClient;
import dev.obsidian.replay.ReplayItem;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Reads a replay folder in the background: sub-folders plus each Flashback replay zip's metadata and thumbnail.
 */
public final class ReplayScanner {

    private static final Gson GSON = new Gson();

    /** What the browser keeps per row. Exactly one of {@code summary} / {@code folder} is set. */
    public record Entry(ReplaySummary summary, Path folder, byte[] iconBytes) {
    }

    private ReplayScanner() {
    }

    public static CompletableFuture<List<ReplayItem<Entry>>> scan(Path dir, LinkedHashMap<String, LinkedHashSet<String>> currentNamespaces) {
        return CompletableFuture.supplyAsync(() -> scanNow(dir, currentNamespaces), Util.backgroundExecutor());
    }

    private static List<ReplayItem<Entry>> scanNow(Path dir, LinkedHashMap<String, LinkedHashSet<String>> currentNamespaces) {
        List<ReplayItem<Entry>> items = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return items;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path path : stream) {
                try {
                    if (Files.isDirectory(path)) {
                        items.add(readFolder(path));
                    } else if (path.getFileName().toString().endsWith(".zip")) {
                        ReplayItem<Entry> replay = readReplay(path, currentNamespaces);
                        if (replay != null) {
                            items.add(replay);
                        }
                    }
                } catch (IOException | RuntimeException e) {
                    ObsidianClient.LOGGER.warn("Skipping unreadable replay entry {}", path, e);
                }
            }
        } catch (IOException e) {
            ObsidianClient.LOGGER.error("Failed to list replay folder {}", dir, e);
        }
        return items;
    }

    private static long createdMillis(BasicFileAttributes attributes) {
        return Math.max(attributes.creationTime().toMillis(), attributes.lastModifiedTime().toMillis());
    }

    private static ReplayItem<Entry> readFolder(Path folder) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(folder, BasicFileAttributes.class);
        int count = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.zip")) {
            for (Path ignored : files) {
                count++;
            }
        }
        String name = folder.getFileName().toString();
        return ReplayItem.folder("folder:" + name, name, createdMillis(attributes), count, new Entry(null, folder, null));
    }

    private static ReplayItem<Entry> readReplay(Path zip, LinkedHashMap<String, LinkedHashSet<String>> currentNamespaces) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(zip, BasicFileAttributes.class);
        String metadataJson = null;
        byte[] icon = null;
        try (FileSystem fs = FileSystems.newFileSystem(zip)) {
            Path metadataPath = fs.getPath("/metadata.json");
            if (Files.exists(metadataPath)) {
                metadataJson = Files.readString(metadataPath);
            }
            Path iconPath = fs.getPath("/icon.png");
            if (Files.exists(iconPath)) {
                icon = Files.readAllBytes(iconPath);
            }
        }
        if (metadataJson == null) {
            return null;
        }
        FlashbackMeta meta = FlashbackMeta.fromJson(GSON.fromJson(metadataJson, JsonObject.class));
        if (meta == null) {
            return null;
        }

        String fileName = zip.getFileName().toString();
        long created = createdMillis(attributes);
        ReplaySummary summary = new ReplaySummary(zip, meta, currentNamespaces, fileName, created, attributes.size(), icon);

        ReplayItem.Status status = !summary.canOpen() ? ReplayItem.Status.UNSUPPORTED
            : summary.hasWarning() ? ReplayItem.Status.WARNING : ReplayItem.Status.OK;
        Component hover = summary.getHoverInfo();
        String message = hover == null ? null : hover.getString();

        return ReplayItem.replay(fileName, summary.getReplayName(), summary.getWorldName(), created,
            meta.totalTicks, attributes.size(), status, message, new Entry(summary, null, icon));
    }
}
