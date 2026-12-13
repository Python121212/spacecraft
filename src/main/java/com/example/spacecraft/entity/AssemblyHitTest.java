package com.example.spacecraft.entity;

/** Precise ray test against a rotated stone cube and the assembler's local collision boxes. */
public final class AssemblyHitTest {
    private AssemblyHitTest() { }

    /** start and end are relative to the stone centre, in world axes; boxes are local min/max sextuples. */
    public static boolean hitsAssembler(double[] start, double[] end, double[] boxes,
                                        double qx, double qy, double qz, double qw) {
        return hitsAssembler(start, end, new double[] {-.5, -.5, -.5, .5, .5, .5}, boxes, qx, qy, qz, qw);
    }

    public static boolean hitsAssembler(double[] start, double[] end, double[] baseBoxes, double[] boxes,
                                        double qx, double qy, double qz, double qw) {
        return firstPart(start, end, baseBoxes, boxes, qx, qy, qz, qw) == 1;
    }

    public static boolean hitsBase(double[] start, double[] end, double[] baseBoxes, double[] boxes,
                                   double qx, double qy, double qz, double qw) {
        return firstPart(start, end, baseBoxes, boxes, qx, qy, qz, qw) == 2;
    }

    private static int firstPart(double[] start, double[] end, double[] baseBoxes, double[] boxes,
                                 double qx, double qy, double qz, double qw) {
        double norm = Math.sqrt(qx*qx + qy*qy + qz*qz + qw*qw);
        if (!Double.isFinite(norm) || norm < 1.0e-9) return 0;
        // The inverse quaternion transforms the ray from world axes to the entity's local axes.
        qx = -qx/norm; qy = -qy/norm; qz = -qz/norm; qw /= norm;
        double[] a = rotate(start, qx, qy, qz, qw);
        double[] b = rotate(end, qx, qy, qz, qw);
        double stone = Double.POSITIVE_INFINITY;
        for (int i = 0; i + 5 < baseBoxes.length; i += 6) stone = Math.min(stone, entry(a, b, baseBoxes, i));
        double assembler = Double.POSITIVE_INFINITY;
        for (int i = 0; i + 5 < boxes.length; i += 6) {
            assembler = Math.min(assembler, entry(a, b, boxes, i));
        }
        // On a shared face, the stone takes priority: a stone click must never open the GUI.
        if (Double.isFinite(assembler) && assembler + 1.0e-7 < stone) return 1;
        return Double.isFinite(stone) ? 2 : 0;
    }

    private static double[] rotate(double[] v, double x, double y, double z, double w) {
        double tx = 2 * (y*v[2] - z*v[1]), ty = 2 * (z*v[0] - x*v[2]), tz = 2 * (x*v[1] - y*v[0]);
        return new double[] {v[0] + w*tx + y*tz - z*ty, v[1] + w*ty + z*tx - x*tz, v[2] + w*tz + x*ty - y*tx};
    }

    private static double entry(double[] a, double[] b, double[] box, int offset) {
        double near = 0, far = 1;
        for (int axis = 0; axis < 3; axis++) {
            double delta = b[axis] - a[axis], min = box[offset + axis], max = box[offset + axis + 3];
            if (Math.abs(delta) < 1.0e-12) {
                if (a[axis] < min || a[axis] > max) return Double.POSITIVE_INFINITY;
            } else {
                double t0 = (min - a[axis]) / delta, t1 = (max - a[axis]) / delta;
                near = Math.max(near, Math.min(t0, t1));
                far = Math.min(far, Math.max(t0, t1));
                if (near > far) return Double.POSITIVE_INFINITY;
            }
        }
        return near;
    }
}
