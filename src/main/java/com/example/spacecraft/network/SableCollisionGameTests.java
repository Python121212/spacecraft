package com.example.spacecraft.network;

import com.example.spacecraft.sablebackport.math.LevelReusedVectors;
import com.example.spacecraft.sablebackport.math.OrientedBoundingBox3d;
import com.example.spacecraft.sablebackport.math.Pose3d;
import com.example.spacecraft.sablebackport.math.SableVoxelCollision;
import com.example.spacecraft.entity.CollisionGeometry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

/** Exercises only the ported math, not yet the Minecraft entity-collision integration. */
@GameTestHolder("spacecraft")
@PrefixGameTestTemplate(false)
public class SableCollisionGameTests {
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void voxelNarrowPhase(GameTestHelper helper) {
        var query = new SableVoxelCollision();
        var pose = new Pose3d();
        var voxel = new AABB(-1, -0.2, -0.2, 1, 0.2, 0.2);
        pose.position().set(10, 5, -7);
        pose.orientation().rotationZ(Math.PI / 4);
        var outside = new AABB(10.7, 4.1, -7.1, 10.9, 4.3, -6.9);
        if (query.query(outside, voxel, pose).lengthSquared() != 0)
            throw new AssertionError("Rotated narrow phase collided outside the actual voxel");
        var inside = new AABB(10.3, 5.3, -7.1, 10.5, 5.5, -6.9);
        var correction = new Vector3d(query.query(inside, voxel, pose));
        if (!Double.isFinite(correction.x) || !Double.isFinite(correction.y) || !Double.isFinite(correction.z) || correction.lengthSquared() < 1e-8)
            throw new AssertionError("Rotated voxel missed entity: " + correction);
        var moved = inside.move(correction.x * 1.001, correction.y * 1.001, correction.z * 1.001);
        if (query.query(moved, voxel, pose).lengthSquared() > 1e-12)
            throw new AssertionError("Collision displacement did not separate the boxes");
        // Fully contained entity needs distance to the enclosing boundary, not overlap length.
        pose.orientation().identity();
        pose.position().zero();
        var contained = new AABB(-0.25, -0.25, -0.25, 0.25, 0.25, 0.25);
        var enclosing = new AABB(-2, -2, -2, 2, 2, 2);
        correction.set(query.query(contained, enclosing, pose));
        if (!Double.isFinite(correction.x) || !Double.isFinite(correction.y) || !Double.isFinite(correction.z) || Math.abs(correction.length() - 2.25) > 1e-8)
            throw new AssertionError("Incorrect containment displacement: " + correction);
        moved = contained.move(correction.x * 1.001, correction.y * 1.001, correction.z * 1.001);
        if (query.query(moved, enclosing, pose).lengthSquared() > 1e-12)
            throw new AssertionError("Contained box remained inside after displacement");
        pose.scale().set(2, 1, 1);
        try {
            query.query(contained, enclosing, pose);
            throw new AssertionError("Non-rigid pose must not silently produce a wrong collision");
        } catch (IllegalArgumentException expected) { }
        System.out.println("SPACECRAFT_SABLE_VOXEL_QUERY_PASSED");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void poseTransforms(GameTestHelper helper) {
        var pose = new Pose3d();
        pose.position().set(5, -2, 9);
        pose.rotationPoint().set(1, 2, -3);
        pose.scale().set(2, 3, 0.5);
        pose.orientation().rotationZ(Math.PI / 2);
        var local = new Vec3(2, 3, -1);
        Vec3 world = pose.transformPosition(local);
        if (world.distanceToSqr(new Vec3(2, 0, 10)) > 1e-18)
            throw new AssertionError("Scaled rotation around a pivot: " + world);
        if (pose.transformPositionInverse(world).distanceToSqr(local) > 1e-18)
            throw new AssertionError("Pose inverse does not recover the local point");
        Vector3d viaMatrix = pose.bakeIntoMatrix(new org.joml.Matrix4d())
            .transformPosition(new Vector3d(local.x, local.y, local.z));
        if (viaMatrix.distanceSquared(world.x, world.y, world.z) > 1e-18)
            throw new AssertionError("Pose matrix differs from point transform");
        // The existing body representation uses no pivot and a unit scale. Match the old
        // quaternion transform for many body positions before using this in rider packets.
        pose.rotationPoint().zero();
        pose.scale().set(1, 1, 1);
        for (int i = 0; i < 100; i++) {
            double angle = i * 0.037;
            pose.orientation().rotationXYZ(angle, angle * 0.4, -angle * 0.7);
            double[] q = {pose.orientation().x, pose.orientation().y, pose.orientation().z, pose.orientation().w};
            double x = i * 0.017 - 0.8, y = i * -0.012 + 0.2, z = i * 0.006 - 0.3;
            double[] old = CollisionGeometry.rotate(x, y, z, q);
            Vec3 actual = pose.transformPosition(new Vec3(x, y, z));
            if (actual.distanceToSqr(new Vec3(old[0]+5, old[1]-2, old[2]+9)) > 1e-18)
                throw new AssertionError("Pose differs from previous rider coordinate transform");
            if (pose.transformPositionInverse(actual).distanceToSqr(new Vec3(x, y, z)) > 1e-18)
                throw new AssertionError("Body pose failed round-trip");
        }
        System.out.println("SPACECRAFT_SABLE_POSE_PASSED");
        helper.succeed();
    }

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
