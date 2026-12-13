package com.example.spacecraft.physics;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/** Loads only on demand, so unsupported platforms can still start Minecraft. */
public final class RapierNative {
    private static boolean loaded;
    private RapierNative() {}

    public static synchronized void load() throws IOException {
        if (loaded) return;
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        boolean android = System.getenv("ANDROID_ROOT") != null || Files.exists(Path.of("/system/build.prop"));
        String platform;
        String extension;
        if (android && (arch.equals("aarch64") || arch.equals("arm64"))) {
            platform = "android-arm64"; extension = ".so";
        } else if (!android && os.contains("linux") && (arch.equals("amd64") || arch.equals("x86_64"))) {
            platform = "linux-x86_64"; extension = ".so";
        } else if (!android && os.contains("windows") && (arch.equals("amd64") || arch.equals("x86_64"))) {
            platform = "windows-x86_64"; extension = ".dll";
        } else {
            throw new IOException("Unsupported platform: os=" + os + ", arch=" + arch + ", android=" + android);
        }
        String resource = "/natives/" + platform + "/spacecraft_physics" + extension;
        try (InputStream in = RapierNative.class.getResourceAsStream(resource)) {
            if (in == null) throw new IOException("Missing native library: " + resource);
            Path library = Files.createTempFile("spacecraft-physics-", extension);
            library.toFile().deleteOnExit();
            Files.copy(in, library, StandardCopyOption.REPLACE_EXISTING);
            System.load(library.toAbsolutePath().toString());
            loaded = true;
        }
    }

    /** First height, minimum height, final height, final vertical velocity, step count. */
    public static native double[] dropTest();

    public static native long createBoxWorld(double[] terrainBoxes);
    public static native long createCompoundBoxWorld(double[] terrainBoxes, double[] attachedBoxes);
    public static native long createVoxelBoxWorld(double[] terrainBoxes, double[] baseBoxes, double[] attachedBoxes);
    public static native double[] stepBoxWorld(long handle);
    public static native void destroyBoxWorld(long handle);
    public static native void updateBodyShapes(long handle, double[] baseBoxes);
    public static native void updateBoxTerrain(long handle, double[] terrainBoxes);
    public static native void impulseBoxWorld(long handle, double ix, double iy, double iz, double px, double py, double pz);

    public static boolean validResult(double[] values) {
        return values != null && values.length == 5
            && Double.isFinite(values[0]) && values[0] < 3.0 && values[0] > 2.9
            && Double.isFinite(values[1]) && values[1] > 0.35 && values[1] < 0.65
            && Double.isFinite(values[2]) && values[2] > 0.40 && values[2] < 0.60
            && Double.isFinite(values[3]) && Math.abs(values[3]) < 0.2
            && values[4] == 180.0;
    }
}
