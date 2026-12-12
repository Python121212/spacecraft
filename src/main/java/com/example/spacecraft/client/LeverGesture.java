package com.example.spacecraft.client;

/** Tracks a lever preview without committing any block changes. */
public final class LeverGesture {
    private static final double THRESHOLD = 6.0;
    private boolean up;
    private boolean chosen;
    private double distance;

    public LeverGesture(boolean initialUp) { up = initialUp; }
    public boolean isUp() { return up; }
    public boolean hasChoice() { return chosen; }

    public void drag(double dy) {
        if (!Double.isFinite(dy)) return;
        distance = Math.max(-100, Math.min(100, distance + dy));
        if (distance <= -THRESHOLD) choose(true);
        else if (distance >= THRESHOLD) choose(false);
    }

    public void choose(boolean up) {
        this.up = up;
        this.chosen = true;
    }
}
