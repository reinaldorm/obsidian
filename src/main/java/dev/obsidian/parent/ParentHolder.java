package dev.obsidian.parent;

import org.jetbrains.annotations.Nullable;

/**
 * Implemented by Flashback keyframes through a mixin: null parenting data ({@code docs/null-parenting-plan.md}).
 * Only camera keyframes use it. Kept on keyframes rather than tracks because Flashback's undo history restores
 * keyframes (with all their data) but recreates deleted tracks empty.
 *
 * <ul>
 *   <li>Null id: set on every keyframe of a Null track.</li>
 *   <li>Parent link: set on every keyframe of a camera parented to a null.</li>
 * </ul>
 */
public interface ParentHolder {

    @Nullable
    String obsidian$getNullId();

    void obsidian$setNullId(@Nullable String nullId);

    @Nullable
    ParentLink obsidian$getParentLink();

    void obsidian$setParentLink(@Nullable ParentLink link);
}
