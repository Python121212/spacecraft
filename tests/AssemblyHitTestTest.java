import com.example.spacecraft.entity.AssemblyHitTest;

public class AssemblyHitTestTest {
    private static void check(boolean actual, boolean expected, String description) {
        if (actual != expected) throw new AssertionError(description);
    }
    private static double[] box(int dx, int dy, int dz) {
        return new double[] {dx-.5, dy-.5, dz-.5, dx+.5, dy+.5, dz+.5};
    }
    private static double[] point(int dx, int dy, int dz, double scale) {
        return new double[] {dx*scale, dy*scale, dz*scale};
    }
    public static void main(String[] args) {
        int[][] directions = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
        for (int[] d : directions) {
            int x=d[0], y=d[1], z=d[2];
            double[] assembler = box(x,y,z);
            check(AssemblyHitTest.hitsAssembler(point(x,y,z,3), point(x,y,z,-3), assembler,0,0,0,1), true, "assembler first");
            check(AssemblyHitTest.hitsAssembler(point(x,y,z,-3), point(x,y,z,3), assembler,0,0,0,1), false, "stone occludes assembler");
            check(AssemblyHitTest.hitsAssembler(point(x,y,z,-3), point(x,y,z,-1), assembler,0,0,0,1), false, "ray ends before both");
        }
        double[] base = box(0,0,0);
        double[] attached = box(1,0,0);
        check(AssemblyHitTest.hitsBase(new double[]{-3,0,0},new double[]{3,0,0},base,attached,0,0,0,1), true, "base hit first");
        check(AssemblyHitTest.hitsBase(new double[]{3,0,0},new double[]{-3,0,0},base,attached,0,0,0,1), false, "assembler occludes base");
        check(AssemblyHitTest.hitsBase(new double[]{3,3,0},new double[]{-3,3,0},base,attached,0,0,0,1), false, "miss has no base hit");
        double[] shape = box(1,0,0);
        double h = Math.sqrt(.5);
        check(AssemblyHitTest.hitsAssembler(new double[]{0,3,0},new double[]{0,-3,0},shape,0,0,h,h), true, "rotated assembler first");
        check(AssemblyHitTest.hitsAssembler(new double[]{0,-3,0},new double[]{0,3,0},shape,0,0,h,h), false, "rotated stone first");
        double[] lowerSlab = {-.5,-.5,-.5,.5,0,.5};
        check(AssemblyHitTest.hitsAssembler(new double[]{-3,.25,0},new double[]{3,.25,0},lowerSlab,shape,0,0,0,1), true, "ray passes above slab to assembler");
        check(AssemblyHitTest.hitsAssembler(new double[]{-3,-.25,0},new double[]{3,-.25,0},lowerSlab,shape,0,0,0,1), false, "slab blocks ray");
        check(AssemblyHitTest.hitsAssembler(new double[]{3,2,0},new double[]{-3,2,0},shape,0,0,0,1), false, "misses both shapes");
        check(AssemblyHitTest.hitsAssembler(new double[]{3,0,0},new double[]{0,0,0},new double[]{.5,-.1,-.1,.7,.1,.1, 1,-.5,-.5,1.5,.5,.5},0,0,0,1), true, "multiple shapes");
        check(AssemblyHitTest.hitsAssembler(new double[]{-3,0,0},new double[]{3,0,0},shape,0,0,0,0), false, "invalid rotation");
        System.out.println("Assembler targeting: six directions, occlusion, misses and rotation passed");
    }
}
