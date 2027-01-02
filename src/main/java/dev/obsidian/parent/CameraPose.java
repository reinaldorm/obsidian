package dev.obsidian.parent;

/**
 * A camera (or null) position and rotation the way Flashback stores a camera keyframe: world position, yaw, pitch and
 * roll in degrees. For a parented camera, the same record holds values relative to its null.
 */
public record CameraPose(double x, double y, double z, double yaw, double pitch, double roll) {

    public static final CameraPose ORIGIN = new CameraPose(0, 0, 0, 0, 0, 0);

    public CameraPose withPosition(CameraPose from) {
        return new CameraPose(from.x, from.y, from.z, this.yaw, this.pitch, this.roll);
    }

    public CameraPose withRotation(CameraPose from) {
        return new CameraPose(this.x, this.y, this.z, from.yaw, from.pitch, from.roll);
    }

    public double[] toArray() {
        return new double[]{this.x, this.y, this.z, this.yaw, this.pitch, this.roll};
    }

    public static CameraPose fromArray(double[] values) {
        if (values == null || values.length != 6) {
            return null;
        }
        for (double value : values) {
            if (!Double.isFinite(value)) {
                return null;
            }
        }
        return new CameraPose(values[0], values[1], values[2], values[3], values[4], values[5]);
    }

    /** True if the positions differ by more than rounding noise. */
    public boolean positionDiffers(CameraPose o) {
        return differs(this.x, o.x) || differs(this.y, o.y) || differs(this.z, o.z);
    }

    /** True if the angles differ by more than rounding noise (angles are stored as floats by Flashback). */
    public boolean rotationDiffers(CameraPose o) {
        return angleDiffers(this.yaw, o.yaw) || angleDiffers(this.pitch, o.pitch) || angleDiffers(this.roll, o.roll);
    }

    private static boolean differs(double a, double b) {
        return Math.abs(a - b) > 1e-6 * Math.max(1, Math.max(Math.abs(a), Math.abs(b)));
    }

    private static boolean angleDiffers(double a, double b) {
        return Math.abs(a - b) > 1e-3;
    }
}
