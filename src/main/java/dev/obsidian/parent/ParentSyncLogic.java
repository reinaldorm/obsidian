package dev.obsidian.parent;

import org.jetbrains.annotations.Nullable;

/** Per-keyframe decisions of the world/local sync, kept free of Flashback types so they can be unit tested. */
public final class ParentSyncLogic {

    private ParentSyncLogic() {
    }

    /**
     * The new local values of a parented keyframe whose world values are now {@code world}.
     *
     * @param positionEdited the world position was changed outside the sync (so it now comes from {@code world})
     * @param rotationEdited the world rotation was changed outside the sync
     */
    public record LocalUpdate(CameraPose local, boolean positionEdited, boolean rotationEdited) {
    }

    /**
     * Values Obsidian wrote last time are trusted as local values; world values edited since (a new capture, a typed
     * value, stock Flashback) are converted under the null's current pose. Position and rotation are decided
     * separately, so editing one keeps the other relative to the null, like After Effects.
     */
    public static LocalUpdate updateLocal(@Nullable ParentLink link, CameraPose world, CameraPose nullPose) {
        if (link == null || link.local() == null || link.world() == null) {
            return new LocalUpdate(ParentTransform.toLocal(nullPose, world), true, true);
        }
        boolean position = world.positionDiffers(link.world());
        boolean rotation = world.rotationDiffers(link.world());
        if (!position && !rotation) {
            return new LocalUpdate(link.local(), false, false);
        }
        CameraPose converted = ParentTransform.toLocal(nullPose, world);
        CameraPose local = link.local();
        if (position) {
            local = local.withPosition(converted);
        }
        if (rotation) {
            local = local.withRotation(converted);
        }
        return new LocalUpdate(local, position, rotation);
    }
}
