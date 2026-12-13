import com.example.spacecraft.physics.RapierNative;
import java.util.Arrays;

public class NativeSmokeTest {
    public static void main(String[] args) throws Exception {
        RapierNative.load();
        double[] result = RapierNative.dropTest();
        System.out.println("Rapier drop test: " + Arrays.toString(result));
        if (!RapierNative.validResult(result)) throw new AssertionError("Unexpected physics result");
        // Spawn center at local y=0, floor top at -3; after landing center is near -2.5.
        long handle = RapierNative.createBoxWorld(new double[] {-4, -4, -4, 4, -3, 4});
        double[] pose = null;
        try {
            for (int i = 0; i < 80; i++) pose = RapierNative.stepBoxWorld(handle);
            System.out.println("Visible box test: " + Arrays.toString(pose));
            if (pose == null || pose.length != 7 || pose[1] < -2.6 || pose[1] > -2.4)
                throw new AssertionError("Box did not land on snapshot floor");
            double x0 = pose[0];
            RapierNative.impulseBoxWorld(handle, 4.0, 0.65, 0.0, pose[0], pose[1] + 0.4, pose[2]);
            for (int i = 0; i < 5; i++) pose = RapierNative.stepBoxWorld(handle);
            System.out.println("After impulse: " + Arrays.toString(pose));
            if (!(pose[0] > x0 + 0.05)) throw new AssertionError("Impulse did not move the box");
            if (Math.abs(pose[5]) < 0.001) throw new AssertionError("Off-center impulse did not rotate the box");
            RapierNative.updateBoxTerrain(handle, new double[] {});
            double y0 = pose[1];
            for (int i = 0; i < 60; i++) pose = RapierNative.stepBoxWorld(handle);
            if (!(pose[1] < y0 - 10)) throw new AssertionError("Box did not fall after terrain removal");
            try {
                RapierNative.impulseBoxWorld(handle, Double.NaN, 0, 0, 0, 0, 0);
                throw new AssertionError("Invalid impulse should fail");
            } catch (IllegalStateException expected) {
                System.out.println("Invalid impulse correctly rejected");
            }
        } finally {
            RapierNative.destroyBoxWorld(handle);
        }
        // An attached lower collider must land before the stone cube: both are one rigid body.
        long compound = RapierNative.createCompoundBoxWorld(
            new double[] {-10, -4, -10, 10, -3, 10},
            new double[] {-0.5, -1.5, -0.5, 0.5, -0.5, 0.5});
        try {
            double[] compoundPose = null;
            for (int i = 0; i < 80; i++) compoundPose = RapierNative.stepBoxWorld(compound);
            System.out.println("Compound box landing: " + Arrays.toString(compoundPose));
            if (compoundPose == null || compoundPose[1] < -1.65 || compoundPose[1] > -1.35)
                throw new AssertionError("Attached collider did not land with stone");
            try {
                RapierNative.updateBodyShapes(compound, new double[] {});
                throw new AssertionError("Empty body shape should be rejected");
            } catch (IllegalStateException expected) { }
            RapierNative.updateBodyShapes(compound, new double[] {-.5,-.5,-.5,.5,.5,.5});
            compoundPose = RapierNative.stepBoxWorld(compound);
            double x = compoundPose[0];
            RapierNative.impulseBoxWorld(compound, 4, 0.65, 0, x, compoundPose[1] + 0.4, compoundPose[2]);
            for (int i = 0; i < 5; i++) compoundPose = RapierNative.stepBoxWorld(compound);
            if (compoundPose[0] <= x + 0.02) throw new AssertionError("Compound body did not move");
        } finally {
            RapierNative.destroyBoxWorld(compound);
        }
        try {
            RapierNative.createCompoundBoxWorld(new double[] {}, new double[] {});
            throw new AssertionError("Missing attached shape should fail");
        } catch (IllegalStateException expected) {
            System.out.println("Empty compound shape correctly rejected");
        }
        // A bottom slab lands with its bottom half, not the old invisible full cube.
        long slab = RapierNative.createVoxelBoxWorld(new double[] {-8,-4,-8,8,-3,8},
            new double[] {-.5,-.5,-.5,.5,0,.5}, new double[] {-.5,.5,-.5,.5,.7,.5});
        try {
            double[] p = null;
            for (int i = 0; i < 100; i++) p = RapierNative.stepBoxWorld(slab);
            if (p == null || p[1] < -2.65 || p[1] > -2.35) throw new AssertionError("Slab did not land: " + Arrays.toString(p));
        } finally { RapierNative.destroyBoxWorld(slab); }
        // A top slab has its bottom at the local origin, and therefore lands half a block lower.
        long topSlab = RapierNative.createVoxelBoxWorld(new double[] {-8,-4,-8,8,-3,8},
            new double[] {-.5,0,-.5,.5,.5,.5}, new double[] {-.5,.5,-.5,.5,.7,.5});
        try {
            double[] p = null;
            for (int i = 0; i < 100; i++) p = RapierNative.stepBoxWorld(topSlab);
            if (p == null || p[1] < -3.15 || p[1] > -2.85) throw new AssertionError("Top slab did not land: " + Arrays.toString(p));
        } finally { RapierNative.destroyBoxWorld(topSlab); }
        try {
            RapierNative.stepBoxWorld(handle);
            throw new AssertionError("Closed handle should fail");
        } catch (IllegalStateException expected) {
            System.out.println("Closed physics handle correctly rejected");
        }
    }
}
