package com.example.spacecraft.sablebackport.math;

import org.joml.Vector2d;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Scratch data needed by the ported Sable OBB algorithm, owned by each caller. */
public final class LevelReusedVectors {
    final Vector3d tempVert1 = new Vector3d(), tempVert2 = new Vector3d(), tempVert3 = new Vector3d();
    final Vector3d tempVert4 = new Vector3d(), tempVert5 = new Vector3d(), tempVert6 = new Vector3d();
    final Vector3d tempmin = new Vector3d(), tempmax = new Vector3d();
    final Vector3dc zero = new Vector3d();
    final Vector2d proj1 = new Vector2d(), proj2 = new Vector2d();
    final Vector3d oppo = new Vector3d(), checker = new Vector3d();
    final Vector3d obbARight = new Vector3d(), obbAUp = new Vector3d(), obbAForward = new Vector3d();
    final Vector3d obbBRight = new Vector3d(), obbBUp = new Vector3d(), obbBForward = new Vector3d();
    final Vector3d[] a = vectors(8), b = vectors(8), checks = vectors(15);

    private static Vector3d[] vectors(int size) {
        Vector3d[] result = new Vector3d[size];
        for (int i = 0; i < size; i++) result[i] = new Vector3d();
        return result;
    }
}
