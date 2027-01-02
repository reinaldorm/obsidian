package dev.obsidian.client.parent;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.types.CameraKeyframeType;
import com.moulberry.flashback.state.KeyframeTrack;
import dev.obsidian.ObsidianClient;
import dev.obsidian.parent.CameraPose;
import dev.obsidian.parent.ParentHolder;
import dev.obsidian.parent.ParentIds;
import dev.obsidian.parent.ParentLink;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Null parenting data on Flashback keyframes ({@code docs/null-parenting-plan.md}, PR N1): access, saving (extra JSON
 * properties stock Flashback ignores) and copying. Only camera keyframes carry it.
 *
 * <pre>
 *   "obsidian_null": "n3k9..."                         every keyframe of a Null track
 *   "obsidian_parent": {"id": "n3k9...",               every keyframe of a camera parented to that null
 *                       "local": [x, y, z, yaw, pitch, roll],
 *                       "world": [x, y, z, yaw, pitch, roll]}
 * </pre>
 */
public final class ParentKeyframes {

    public static final String JSON_NULL = "obsidian_null";
    public static final String JSON_PARENT = "obsidian_parent";

    /** Set while Flashback reads the clipboard: pasted keyframes don't bring their null or parent with them. */
    private static final ThreadLocal<Boolean> READING_CLIPBOARD = ThreadLocal.withInitial(() -> false);

    private ParentKeyframes() {
    }

    // ------------------------------------------------------------------ access

    @Nullable
    public static String nullId(Keyframe keyframe) {
        return ((ParentHolder) keyframe).obsidian$getNullId();
    }

    public static void setNullId(Keyframe keyframe, @Nullable String nullId) {
        ((ParentHolder) keyframe).obsidian$setNullId(nullId);
    }

    @Nullable
    public static ParentLink link(Keyframe keyframe) {
        return ((ParentHolder) keyframe).obsidian$getParentLink();
    }

    public static void setLink(Keyframe keyframe, @Nullable ParentLink link) {
        ((ParentHolder) keyframe).obsidian$setParentLink(link);
    }

    public static boolean isCamera(KeyframeTrack track) {
        return track.keyframeType == CameraKeyframeType.INSTANCE;
    }

    /** The null id of a Null track (read from its first keyframe; the sync keeps all keyframes the same). */
    @Nullable
    public static String nullIdOf(KeyframeTrack track) {
        if (!isCamera(track) || track.keyframesByTick.isEmpty()) {
            return null;
        }
        return nullId(track.keyframesByTick.firstEntry().getValue());
    }

    /** The id of the null a camera track is parented to, or null. */
    @Nullable
    public static String parentIdOf(KeyframeTrack track) {
        if (!isCamera(track) || track.keyframesByTick.isEmpty()) {
            return null;
        }
        Keyframe first = track.keyframesByTick.firstEntry().getValue();
        ParentLink link = nullId(first) == null ? link(first) : null;
        return link == null ? null : link.nullId();
    }

    public static boolean isNull(KeyframeTrack track) {
        return nullIdOf(track) != null;
    }

    /** True if any keyframe of the map is parented (used by separate channels to leave these tracks to the sync). */
    public static boolean hasParentLinks(Map<Integer, Keyframe> keyframes) {
        for (Keyframe keyframe : keyframes.values()) {
            if (link(keyframe) != null) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static KeyframeTrack findNull(List<KeyframeTrack> tracks, @Nullable String nullId) {
        if (nullId == null) {
            return null;
        }
        for (KeyframeTrack track : tracks) {
            if (nullId.equals(nullIdOf(track))) {
                return track;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ values

    public static CameraPose pose(CameraKeyframe keyframe) {
        return new CameraPose(keyframe.position.x, keyframe.position.y, keyframe.position.z,
            keyframe.yaw, keyframe.pitch, keyframe.roll);
    }

    /** Writes {@code pose} into the keyframe's own (world) fields; angles are floats in Flashback. */
    public static void setPose(CameraKeyframe keyframe, CameraPose pose) {
        keyframe.position.set(pose.x(), pose.y(), pose.z());
        keyframe.yaw = (float) pose.yaw();
        keyframe.pitch = (float) pose.pitch();
        keyframe.roll = (float) pose.roll();
    }

    // ------------------------------------------------------------------ persistence

    public static void write(Keyframe keyframe, JsonObject json) {
        String nullId = nullId(keyframe);
        if (nullId != null) {
            json.addProperty(JSON_NULL, nullId);
        }
        ParentLink link = link(keyframe);
        if (link != null) {
            JsonObject object = new JsonObject();
            object.addProperty("id", link.nullId());
            if (link.local() != null) {
                object.add("local", array(link.local()));
            }
            if (link.world() != null) {
                object.add("world", array(link.world()));
            }
            json.add(JSON_PARENT, object);
        }
    }

    /** Reads the parenting data; anything missing or invalid leaves the keyframe unparented. */
    public static void read(Keyframe keyframe, JsonElement json) {
        if (READING_CLIPBOARD.get() || !(keyframe instanceof CameraKeyframe) || !(json instanceof JsonObject object)) {
            return;
        }
        try {
            if (object.has(JSON_NULL)) {
                String nullId = object.get(JSON_NULL).getAsString();
                setNullId(keyframe, ParentIds.valid(nullId) ? nullId : null);
            }
            if (object.has(JSON_PARENT)) {
                JsonObject parent = object.getAsJsonObject(JSON_PARENT);
                String nullId = parent.get("id").getAsString();
                if (ParentIds.valid(nullId)) {
                    CameraPose local = parent.has("local") ? pose(parent.getAsJsonArray("local")) : null;
                    CameraPose world = parent.has("world") ? pose(parent.getAsJsonArray("world")) : null;
                    setLink(keyframe, new ParentLink(nullId, local, world));
                }
            }
        } catch (RuntimeException e) {
            ObsidianClient.LOGGER.warn("Ignoring invalid parenting data on a keyframe: {}", object, e);
        }
    }

    /** Copies the parenting data of {@code from} onto {@code to} (immutable values, so sharing is safe). */
    public static void copy(Keyframe from, Keyframe to) {
        setNullId(to, nullId(from));
        setLink(to, link(from));
    }

    /** Runs a clipboard read; keyframes parsed inside it come without parenting data. */
    public static <T> T readingClipboard(java.util.function.Supplier<T> read) {
        boolean previous = READING_CLIPBOARD.get();
        READING_CLIPBOARD.set(true);
        try {
            return read.get();
        } finally {
            READING_CLIPBOARD.set(previous);
        }
    }

    private static JsonArray array(CameraPose pose) {
        JsonArray array = new JsonArray();
        for (double value : pose.toArray()) {
            array.add(value);
        }
        return array;
    }

    @Nullable
    private static CameraPose pose(JsonArray array) {
        double[] values = new double[array.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = array.get(i).getAsDouble();
        }
        return CameraPose.fromArray(values);
    }
}
