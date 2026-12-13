package com.example.spacecraft.block;

/** Deliberately conservative gate for the first expansion beyond stone. */
public final class AssemblyBlockPolicy {
    private AssemblyBlockPolicy() { }

    public static boolean supports(boolean vanilla, boolean knownClass, boolean air, boolean hasData,
                                   boolean hasFluid, boolean unbreakable, boolean model, boolean fullCube,
                                   boolean canSurvive) {
        return vanilla && knownClass && !air && !hasData && !hasFluid && !unbreakable
            && model && fullCube && canSurvive;
    }
}
