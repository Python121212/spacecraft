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
