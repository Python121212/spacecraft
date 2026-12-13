/*
 * Adapted from the oriented-box narrow phase in Sable 2.0.6
 * SubLevelEntityCollision.collide, commit ad8b4d377741fbd923f4d863b2cf9e462daff9a6.
 * This is only a shape-query primitive, not the full SubLevel collision solver.
 * License and provenance: META-INF/licenses/spacecraft/SABLE-LICENSE.md.
 */
package com.example.spacecraft.sablebackport.math;

import net.minecraft.world.phys.AABB;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Narrow-phase query for one upright entity AABB and one local voxel box. Not thread-safe. */
public final class SableVoxelCollision {
    private final LevelReusedVectors context = new LevelReusedVectors();
    private final OrientedBoundingBox3d entity = new OrientedBoundingBox3d(context);
    private final OrientedBoundingBox3d voxel = new OrientedBoundingBox3d(context);
    private final Vector3d result = new Vector3d();

    /**
     * Returns displacement for the entity box, or zero if separated or touching.
     * The returned vector belongs to this query and is overwritten by the next call.
     * Pose scale is restricted to one because Sable's physics shapes use rigid transforms.
     * Callers must still resolve world collisions and prevent tunnelling.
     */
    public Vector3d query(AABB worldEntity, AABB localVoxel, Pose3dc pose) {
        if (!finiteBounds(worldEntity) || !finiteBounds(localVoxel)
                || !finite(pose.position()) || !finite(pose.rotationPoint()) || !finite(pose.scale())
                || !Double.isFinite(pose.orientation().x()) || !Double.isFinite(pose.orientation().y())
                || !Double.isFinite(pose.orientation().z()) || !Double.isFinite(pose.orientation().w())
                || Math.abs(pose.orientation().lengthSquared() - 1.0) > 1.0e-5
                || Math.abs(pose.scale().x() - 1.0) > 1.0e-9
                || Math.abs(pose.scale().y() - 1.0) > 1.0e-9
                || Math.abs(pose.scale().z() - 1.0) > 1.0e-9)
            throw new IllegalArgumentException("Invalid voxel bounds or non-rigid pose");
        entity.set(new Vector3d((worldEntity.minX + worldEntity.maxX) * 0.5,
                (worldEntity.minY + worldEntity.maxY) * 0.5, (worldEntity.minZ + worldEntity.maxZ) * 0.5),
            new Vector3d(worldEntity.getXsize(), worldEntity.getYsize(), worldEntity.getZsize()), new Quaterniond());
        Vector3d center = new Vector3d((localVoxel.minX + localVoxel.maxX) * 0.5,
            (localVoxel.minY + localVoxel.maxY) * 0.5, (localVoxel.minZ + localVoxel.maxZ) * 0.5);
        pose.transformPosition(center);
        voxel.set(center, new Vector3d(localVoxel.getXsize(), localVoxel.getYsize(), localVoxel.getZsize()), pose.orientation());
        return OrientedBoundingBox3d.sat(entity, voxel, result);
    }

    private static boolean finite(org.joml.Vector3dc v) {
        return Double.isFinite(v.x()) && Double.isFinite(v.y()) && Double.isFinite(v.z());
    }

    private static boolean finiteBounds(AABB b) {
        return Double.isFinite(b.minX) && Double.isFinite(b.minY) && Double.isFinite(b.minZ)
            && Double.isFinite(b.maxX) && Double.isFinite(b.maxY) && Double.isFinite(b.maxZ)
            && b.getXsize() > 0 && b.getYsize() > 0 && b.getZsize() > 0;
    }
}
