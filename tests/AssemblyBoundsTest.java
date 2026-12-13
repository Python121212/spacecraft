import com.example.spacecraft.entity.AssemblyBounds;

public class AssemblyBoundsTest {
    private static void close(double a, double b) {
        if (Math.abs(a - b) > 1e-6) throw new AssertionError(a + " != " + b);
    }
    private static void check(double[] actual, double... expected) {
        for (int i = 0; i < 6; i++) close(actual[i], expected[i]);
    }
    public static void main(String[] args) {
        check(AssemblyBounds.rotated(1,0,0,0,0,0,1), -.5,-.5,-.5,1.5,.5,.5);
        check(AssemblyBounds.rotated(-1,0,0,0,0,0,1), -1.5,-.5,-.5,.5,.5,.5);
        check(AssemblyBounds.rotated(0,1,0,0,0,0,1), -.5,-.5,-.5,.5,1.5,.5);
        check(AssemblyBounds.rotated(0,-1,0,0,0,0,1), -.5,-1.5,-.5,.5,.5,.5);
        check(AssemblyBounds.rotated(0,0,1,0,0,0,1), -.5,-.5,-.5,.5,.5,1.5);
        check(AssemblyBounds.rotated(0,0,-1,0,0,0,1), -.5,-.5,-1.5,.5,.5,.5);
        double half = Math.sqrt(.5);
        check(AssemblyBounds.rotated(1,0,0,0,0,half,half), -.5,-.5,-.5,.5,1.5,.5);
        check(AssemblyBounds.rotated(1,0,0,0,0,2*half,2*half), -.5,-.5,-.5,.5,1.5,.5);
        check(AssemblyBounds.rotated(1,0,0,0,0,0,0), -.5,-.5,-.5,1.5,.5,.5);
        System.out.println("Assembly selection bounds: all directions and rotation passed");
    }
}
