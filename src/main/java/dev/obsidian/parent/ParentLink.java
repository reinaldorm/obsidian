package dev.obsidian.parent;

import org.jetbrains.annotations.Nullable;

/**
 * Stored on each keyframe of a camera parented to a null: which null, the camera's values relative to that null
 * ({@code local}, what Obsidian plays), and the world values Obsidian last wrote into the keyframe ({@code world}).
 * A keyframe whose world values no longer match {@code world} was edited in world space (a new capture, a typed value,
 * stock Flashback), so its local values are recomputed from it.
 */
public record ParentLink(String nullId, @Nullable CameraPose local, @Nullable CameraPose world) {

    /** A link that has no local values yet: the next sync computes them from the keyframe's world values. */
    public static ParentLink fresh(String nullId) {
        return new ParentLink(nullId, null, null);
    }
}
