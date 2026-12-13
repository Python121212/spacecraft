package com.example.spacecraft.entity;

/** Conservative world-axis bounds of the stone and its attached assembler, relative to the stone centre. */
public final class AssemblyBounds {
    private AssemblyBounds() { }

    public static double[] rotated(int dx, int dy, int dz, double x, double y, double z, double w) {
        return rotated(dx, dy, dz, 0, 0, 0, false, x, y, z, w);
    }

    public static double[] rotated(int dx, int dy, int dz, int ex, int ey, int ez, boolean extra, double x, double y, double z, double w) {
        double norm = Math.sqrt(x*x + y*y + z*z + w*w);
        if (!Double.isFinite(norm) || norm < 1.0e-9) { x = y = z = 0; w = 1; }
        else { x /= norm; y /= norm; z /= norm; w /= norm; }
        double[] result = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY,
                           Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (int block = 0; block < (extra ? 3 : 2); block++) {
            for (int corner = 0; corner < 8; corner++) {
                double vx = ((corner & 1) == 0 ? -0.5 : 0.5) + (block == 1 ? dx : block == 2 ? ex : 0);
                double vy = ((corner & 2) == 0 ? -0.5 : 0.5) + (block == 1 ? dy : block == 2 ? ey : 0);
                double vz = ((corner & 4) == 0 ? -0.5 : 0.5) + (block == 1 ? dz : block == 2 ? ez : 0);
                // q * v * conjugate(q)
                double tx = 2 * (y * vz - z * vy), ty = 2 * (z * vx - x * vz), tz = 2 * (x * vy - y * vx);
                double rx = vx + w * tx + y * tz - z * ty;
                double ry = vy + w * ty + z * tx - x * tz;
                double rz = vz + w * tz + x * ty - y * tx;
                double[] v = {rx, ry, rz};
                for (int i = 0; i < 3; i++) { result[i] = Math.min(result[i], v[i]); result[i + 3] = Math.max(result[i + 3], v[i]); }
            }
        }
        return result;
    }
}
