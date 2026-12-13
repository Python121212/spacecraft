import com.example.spacecraft.block.AssemblyBlockPolicy;

public class AssemblyBlockPolicyTest {
    public static void main(String[] args) {
        boolean[] valid = {true, true, false, false, false, false, true, true, true};
        if (!supported(valid)) throw new AssertionError("Expected safe full cube to be supported");
        for (int i = 0; i < valid.length; i++) {
            boolean[] rejected = valid.clone();
            rejected[i] = !rejected[i];
            if (supported(rejected)) throw new AssertionError("Safety check " + i + " was not enforced");
        }
        System.out.println("Block selection safety gates passed");
    }
    private static boolean supported(boolean[] b) {
        return AssemblyBlockPolicy.supports(b[0], b[1], b[2], b[3], b[4], b[5], b[6], b[7], b[8]);
    }
}
