import com.example.spacecraft.entity.CollisionGeometry;

public class CollisionGeometryTest {
    private static void close(double a, double b) { if (Math.abs(a-b) > 1e-6) throw new AssertionError(a + " != " + b); }
    private static void check(double[] a, double... b) { for (int i=0;i<b.length;i++) close(a[i],b[i]); }
    public static void main(String[] args) {
        double[] identity = CollisionGeometry.quaternion(0,0,0,1);
        double half = Math.sqrt(.5), q[] = CollisionGeometry.quaternion(0,half,0,half);
        double[] slab = {-.5,-.5,-.5,.5,0,.5};
        check(CollisionGeometry.rotatedBox(slab, 0, identity, 1, 2, 3), .5,1.5,2.5,1.5,2,3.5);
        check(CollisionGeometry.rotatedBox(new double[]{0,0,0,1,2,3}, 0, q, 0,0,0), 0,0,-1,3,2,0);
        check(CollisionGeometry.carryPoint(1,2,3,new double[]{0,0,0},identity,new double[]{.25,.5,-.25},identity), .25,.5,-.25);
        check(CollisionGeometry.carryPoint(1,0,0,new double[]{0,0,0},identity,new double[]{0,0,0},q), -1,0,-1);
        check(CollisionGeometry.quaternion(0,0,0,0), 0,0,0,1);
        System.out.println("Collision geometry and rider pose transforms passed");
    }
}
