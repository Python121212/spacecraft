package com.example.spacecraft.network;

import java.util.concurrent.atomic.AtomicInteger;

/** Test-only counters, disabled unless the integration-test JVM flag is present. */
public final class RiderDiagnostics {
    public static final boolean ENABLED = Boolean.getBoolean("spacecraft.rideIntegration");
    public static final AtomicInteger SENT = new AtomicInteger();
    public static final AtomicInteger REJECTED = new AtomicInteger();
    public static final AtomicInteger CORRECTED = new AtomicInteger();
    public static final AtomicInteger UNGROUNDED = new AtomicInteger();
    public static final AtomicInteger NO_SUPPORT = new AtomicInteger();
    public static final AtomicInteger CLIENT_TELEPORT = new AtomicInteger();
    private RiderDiagnostics() { }
    public static void reset() {
        SENT.set(0); REJECTED.set(0); CORRECTED.set(0); UNGROUNDED.set(0); NO_SUPPORT.set(0); CLIENT_TELEPORT.set(0);
    }
}
