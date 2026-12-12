package com.example.spacecraft.block;

/** Maps the logical GUI state to the model pose used for a placement orientation. */
public final class LeverOrientation {
    private LeverOrientation() { }

    public static boolean useUpPose(boolean leverUp, boolean onWall) {
        // A 90-degree wall rotation reverses the original model's vertical lever motion.
        return leverUp != onWall;
    }
}
