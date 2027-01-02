package dev.obsidian.parent;

/**
 * The maths of null parenting ({@code docs/null-parenting-plan.md}). A camera's rotation follows Flashback's
 * convention: orientation = rotY(180° - yaw) * rotX(-pitch) * rotZ(roll), in Minecraft's world axes. A null is a
 * camera pose too; its transform is the rotation that turns the reference view (yaw, pitch and roll all zero, looking
 * along +Z) into the null's view, plus the null's position. So a null with no rotation only moves its children, and a
 * child with all-zero local values sits exactly at the null's view.
 */
public final class ParentTransform {

    /** The reference view's orientation: yaw 0 looks along +Z. */
    private static final Quat REFERENCE = Quat.rotY(Math.PI);

    /** |m12| above this is treated as looking straight up or down, where yaw and roll share one axis. */
    private static final double GIMBAL = 1 - 1e-9;

    private ParentTransform() {
    }

    public static Quat orientation(double yaw, double pitch, double roll) {
        return Quat.rotY(Math.toRadians(180 - yaw))
            .mul(Quat.rotX(Math.toRadians(-pitch)))
            .mul(Quat.rotZ(Math.toRadians(roll)));
    }

    /** The rotation a null applies to its children. */
    public static Quat frame(CameraPose nul) {
        return orientation(nul.yaw(), nul.pitch(), nul.roll()).mul(REFERENCE.conjugate()).normalized();
    }

    /** World values of a camera with {@code local} values under {@code nul}. */
    public static CameraPose toWorld(CameraPose nul, CameraPose local) {
        Quat frame = frame(nul);
        double[] offset = frame.rotate(local.x(), local.y(), local.z());
        Quat world = frame.mul(orientation(local.yaw(), local.pitch(), local.roll()));
        double[] angles = angles(world, nul.yaw() + local.yaw(), nul.roll() + local.roll());
        return new CameraPose(nul.x() + offset[0], nul.y() + offset[1], nul.z() + offset[2], angles[0], angles[1], angles[2]);
    }

    /** Values relative to {@code nul} of a camera at {@code world}. */
    public static CameraPose toLocal(CameraPose nul, CameraPose world) {
        Quat inverse = frame(nul).conjugate();
        double[] offset = inverse.rotate(world.x() - nul.x(), world.y() - nul.y(), world.z() - nul.z());
        Quat local = inverse.mul(orientation(world.yaw(), world.pitch(), world.roll()));
        double[] angles = angles(local, world.yaw() - nul.yaw(), world.roll() - nul.roll());
        return new CameraPose(offset[0], offset[1], offset[2], angles[0], angles[1], angles[2]);
    }

    /**
     * Yaw, pitch and roll (degrees) of an orientation. Pitch is within [-90, 90] like Minecraft's; yaw and roll are
     * the equivalent angles (mod 360) closest to the hints, so values stay continuous and interpolation never spins
     * the long way round. Looking straight up or down, the roll hint is kept and yaw takes the rest.
     */
    public static double[] angles(Quat q, double yawHint, double rollHint) {
        double m12 = q.m(1, 2);
        double a;
        double b;
        double c;
        if (Math.abs(m12) < GIMBAL) {
            b = Math.asin(-m12);
            a = Math.atan2(q.m(0, 2), q.m(2, 2));
            c = Math.atan2(q.m(1, 0), q.m(1, 1));
        } else {
            b = m12 < 0 ? Math.PI / 2 : -Math.PI / 2;
            c = Math.toRadians(rollHint);
            double sum = Math.atan2(-q.m(2, 0), q.m(0, 0));
            a = m12 < 0 ? sum + c : sum - c;
        }
        double yaw = near(180 - Math.toDegrees(a), yawHint);
        double pitch = -Math.toDegrees(b);
        double roll = near(Math.toDegrees(c), rollHint);
        return new double[]{yaw, pitch, roll};
    }

    /** {@code angle} plus the multiple of 360 that brings it closest to {@code hint}. */
    public static double near(double angle, double hint) {
        if (!Double.isFinite(hint)) {
            return angle;
        }
        return angle + 360 * Math.rint((hint - angle) / 360);
    }
}
