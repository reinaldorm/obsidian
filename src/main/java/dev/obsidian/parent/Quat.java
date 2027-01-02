package dev.obsidian.parent;

/** A rotation quaternion (w + xi + yj + zk), immutable. Only the few operations null parenting needs. */
public record Quat(double w, double x, double y, double z) {

    public static final Quat IDENTITY = new Quat(1, 0, 0, 0);

    public static Quat rotX(double radians) {
        return new Quat(Math.cos(radians / 2), Math.sin(radians / 2), 0, 0);
    }

    public static Quat rotY(double radians) {
        return new Quat(Math.cos(radians / 2), 0, Math.sin(radians / 2), 0);
    }

    public static Quat rotZ(double radians) {
        return new Quat(Math.cos(radians / 2), 0, 0, Math.sin(radians / 2));
    }

    /** {@code this * other}: rotate by {@code other} first, then by {@code this}. */
    public Quat mul(Quat o) {
        return new Quat(
            this.w * o.w - this.x * o.x - this.y * o.y - this.z * o.z,
            this.w * o.x + this.x * o.w + this.y * o.z - this.z * o.y,
            this.w * o.y - this.x * o.z + this.y * o.w + this.z * o.x,
            this.w * o.z + this.x * o.y - this.y * o.x + this.z * o.w);
    }

    /** The inverse rotation (for a unit quaternion). */
    public Quat conjugate() {
        return new Quat(this.w, -this.x, -this.y, -this.z);
    }

    public Quat normalized() {
        double length = Math.sqrt(this.w * this.w + this.x * this.x + this.y * this.y + this.z * this.z);
        return length == 0 ? IDENTITY : new Quat(this.w / length, this.x / length, this.y / length, this.z / length);
    }

    /** The vector {@code (vx, vy, vz)} rotated by this quaternion. */
    public double[] rotate(double vx, double vy, double vz) {
        // v' = v + 2w(q x v) + 2 q x (q x v)
        double cx = this.y * vz - this.z * vy;
        double cy = this.z * vx - this.x * vz;
        double cz = this.x * vy - this.y * vx;
        double ccx = this.y * cz - this.z * cy;
        double ccy = this.z * cx - this.x * cz;
        double ccz = this.x * cy - this.y * cx;
        return new double[]{
            vx + 2 * (this.w * cx + ccx),
            vy + 2 * (this.w * cy + ccy),
            vz + 2 * (this.w * cz + ccz)};
    }

    /** Rotation matrix entry {@code m[row][col]}. */
    double m(int row, int col) {
        double xx = this.x * this.x, yy = this.y * this.y, zz = this.z * this.z;
        double xy = this.x * this.y, xz = this.x * this.z, yz = this.y * this.z;
        double wx = this.w * this.x, wy = this.w * this.y, wz = this.w * this.z;
        return switch (row * 3 + col) {
            case 0 -> 1 - 2 * (yy + zz);
            case 1 -> 2 * (xy - wz);
            case 2 -> 2 * (xz + wy);
            case 3 -> 2 * (xy + wz);
            case 4 -> 1 - 2 * (xx + zz);
            case 5 -> 2 * (yz - wx);
            case 6 -> 2 * (xz - wy);
            case 7 -> 2 * (yz + wx);
            default -> 1 - 2 * (xx + yy);
        };
    }

    /** True if both describe the same rotation (q and -q are the same rotation). */
    public boolean sameRotation(Quat o, double epsilon) {
        double dot = Math.abs(this.w * o.w + this.x * o.x + this.y * o.y + this.z * o.z);
        return dot >= 1 - epsilon;
    }
}
