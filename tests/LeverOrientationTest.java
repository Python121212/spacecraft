import com.example.spacecraft.block.LeverOrientation;

public class LeverOrientationTest {
    public static void main(String[] args) {
        check(!LeverOrientation.useUpPose(false, false), "floor/ceiling down");
        check(LeverOrientation.useUpPose(true, false), "floor/ceiling up");
        check(LeverOrientation.useUpPose(false, true), "wall down");
        check(!LeverOrientation.useUpPose(true, true), "wall up");
        System.out.println("Lever collision pose mapping passed");
    }
    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
    }
}
