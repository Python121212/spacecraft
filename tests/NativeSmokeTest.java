import com.example.spacecraft.physics.RapierNative;
import java.util.Arrays;

public class NativeSmokeTest {
    public static void main(String[] args) throws Exception {
        RapierNative.load();
        double[] result = RapierNative.dropTest();
        System.out.println("Rapier drop test: " + Arrays.toString(result));
        if (!RapierNative.validResult(result)) throw new AssertionError("Unexpected physics result");
    }
}
