package com.example.spacecraft.network;

import com.example.spacecraft.sablebackport.math.LevelReusedVectors;
import com.example.spacecraft.sablebackport.math.OrientedBoundingBox3d;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Exercises only the ported math, not yet the Minecraft entity-collision integration. */
@GameTestHolder("spacecraft")
@PrefixGameTestTemplate(false)
public class SableCollisionGameTests {
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void orientedCollisionMath(GameTestHelper helper) {
        var context = new LevelReusedVectors();
        var a = new OrientedBoundingBox3d(-0.75, 0, 0, 2, 2, 2, new Quaterniond(), context);
        var b = new OrientedBoundingBox3d(0, 0, 0, 2, 2, 2, new Quaterniond(), context);
        Vector3d separation = OrientedBoundingBox3d.sat(a, b);
        if (Math.abs(separation.x + 1.25) > 1e-6 || Math.abs(separation.y) > 1e-6 || Math.abs(separation.z) > 1e-6)
            throw new AssertionError("Axis-aligned collision result: " + separation);
        a.setPosition(new Vector3d(-3, 0, 0));
        if (OrientedBoundingBox3d.sat(a, b).lengthSquared() != 0.0)
            throw new AssertionError("Separated boxes must not overlap");
        a.set(new Vector3d(0, 0, 0), new Vector3d(2, 0.4, 0.4), new Quaterniond().rotateZ(Math.PI / 4));
        b.set(new Vector3d(0.8, -0.8, 0), new Vector3d(0.2, 0.2, 0.2), new Quaterniond());
        if (OrientedBoundingBox3d.sat(a, b).lengthSquared() != 0.0)
            throw new AssertionError("Rotated box must not collide merely because its AABB overlaps");
        b.setPosition(new Vector3d(0.4, 0.4, 0));
        separation = OrientedBoundingBox3d.sat(a, b);
        if (!Double.isFinite(separation.x) || !Double.isFinite(separation.y) || !Double.isFinite(separation.z) || separation.lengthSquared() < 1e-10)
            throw new AssertionError("Rotated overlap was not detected: " + separation);
        System.out.println("SPACECRAFT_SABLE_OBB_MATH_PASSED");
        helper.succeed();
    }
}
