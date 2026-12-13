package com.example.spacecraft.entity;

/** Quaternion transforms and conservative world-axis collision bounds, independent of Minecraft. */
public final class CollisionGeometry {
    private CollisionGeometry() { }
    public static double[] quaternion(double x, double y, double z, double w) {
        double norm = Math.sqrt(x*x + y*y + z*z + w*w);
        return !Double.isFinite(norm) || norm < 1e-9 ? new double[]{0,0,0,1} : new double[]{x/norm,y/norm,z/norm,w/norm};
    }
    public static double[] rotate(double x, double y, double z, double[] q) {
        double tx = 2 * (q[1]*z - q[2]*y), ty = 2 * (q[2]*x - q[0]*z), tz = 2 * (q[0]*y - q[1]*x);
        return new double[]{x + q[3]*tx + q[1]*tz - q[2]*ty,
            y + q[3]*ty + q[2]*tx - q[0]*tz, z + q[3]*tz + q[0]*ty - q[1]*tx};
    }
    public static double[] rotatedBox(double[] box, int offset, double[] q, double cx, double cy, double cz) {
        double[] result = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (int corner = 0; corner < 8; corner++) {
            double[] p = rotate(box[offset + ((corner & 1) == 0 ? 0 : 3)], box[offset + ((corner & 2) == 0 ? 1 : 4)],
                box[offset + ((corner & 4) == 0 ? 2 : 5)], q);
            p[0] += cx; p[1] += cy; p[2] += cz;
            for (int i = 0; i < 3; i++) { result[i] = Math.min(result[i], p[i]); result[i+3] = Math.max(result[i+3], p[i]); }
        }
        return result;
    }
    /** Transform a world point with a body from its old pose into its new pose. */
    public static double[] carryPoint(double x, double y, double z, double[] oldCenter, double[] oldQ, double[] newCenter, double[] newQ) {
        double[] inverse = {-oldQ[0], -oldQ[1], -oldQ[2], oldQ[3]};
        double[] local = rotate(x - oldCenter[0], y - oldCenter[1], z - oldCenter[2], inverse);
        double[] moved = rotate(local[0], local[1], local[2], newQ);
        return new double[]{moved[0] + newCenter[0] - x, moved[1] + newCenter[1] - y, moved[2] + newCenter[2] - z};
    }
}
