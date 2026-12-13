package com.chrislaforetsoftware.math;

/**
 * Pressure to height conversion.
 */
public class Barometry {

    private Barometry() {
        // maintains this class as a static class
    }

    /** Standard sea level pressure in pascals, used when no local reference is known. */
    public static final double STANDARD_SEA_LEVEL_PASCALS = 101325.0;

    /**
     * Height of pressure above the level where the pressure is referencePascals, using the standard
     * atmosphere.  About 8.4 m per hPa near sea level.  With the reference taken as the starting pressure
     * this is height gained since the start, and the weather shifting the pressure shows up as slow drift.
     */
    public static double altitudeMeters(double pressurePascals, double referencePascals) {
        if (pressurePascals <= 0 || referencePascals <= 0) {
            throw new IllegalArgumentException("Pressures must be positive");
        }
        return 44330.0 * (1.0 - Math.pow(pressurePascals / referencePascals, 1.0 / 5.255));
    }
}
