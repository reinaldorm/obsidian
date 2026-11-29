package dev.obsidian.replay;

import java.util.Locale;
import java.util.Objects;

/**
 * One row in the replay browser: either a replay file or a folder of replays.
 * Pure data, so the browser logic can be tested without Minecraft.
 *
 * @param <T> whatever the UI needs to act on the item (e.g. Flashback's ReplaySummary)
 */
public record ReplayItem<T>(
    Kind kind,
    String key,
    String name,
    String worldName,
    long createdMillis,
    int durationTicks,
    long fileSizeBytes,
    int replayCount,
    Status status,
    String statusMessage,
    T payload
) {

    public enum Kind { FOLDER, REPLAY }

    public enum Status {
        /** Opens normally. */
        OK,
        /** Opens, but may not load correctly (different data version or mods). */
        WARNING,
        /** Recorded on an incompatible Minecraft version; cannot be opened. */
        UNSUPPORTED
    }

    public ReplayItem {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(status, "status");
    }

    public static <T> ReplayItem<T> folder(String key, String name, long createdMillis, int replayCount, T payload) {
        return new ReplayItem<>(Kind.FOLDER, key, name, null, createdMillis, -1, -1, replayCount, Status.OK, null, payload);
    }

    public static <T> ReplayItem<T> replay(String key, String name, String worldName, long createdMillis,
                                           int durationTicks, long fileSizeBytes, Status status, String statusMessage, T payload) {
        return new ReplayItem<>(Kind.REPLAY, key, name, worldName, createdMillis, durationTicks, fileSizeBytes, 0, status, statusMessage, payload);
    }

    public boolean isFolder() {
        return this.kind == Kind.FOLDER;
    }

    public boolean canOpen() {
        return this.status != Status.UNSUPPORTED;
    }

    /** Case-insensitive match on name, file key and world name. {@code query} must already be lower case. */
    public boolean matches(String query) {
        if (query.isEmpty()) {
            return true;
        }
        return this.name.toLowerCase(Locale.ROOT).contains(query)
            || this.key.toLowerCase(Locale.ROOT).contains(query)
            || (this.worldName != null && this.worldName.toLowerCase(Locale.ROOT).contains(query));
    }
}
