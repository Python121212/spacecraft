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
        try {
            RapierNative.stepBoxWorld(handle);
            throw new AssertionError("Closed handle should fail");
        } catch (IllegalStateException expected) {
            System.out.println("Closed physics handle correctly rejected");
        }
    }
}
