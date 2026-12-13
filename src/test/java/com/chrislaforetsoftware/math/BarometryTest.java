package com.chrislaforetsoftware.math;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BarometryTest {

    @Test
    void givenSamePressureAsReference_whenComputingAltitude_thenItIsZero() {
        assertEquals(0.0, Barometry.altitudeMeters(100000.0, 100000.0), 1e-9);
    }

    @Test
    void givenOneHectopascalLower_whenComputingAltitudeNearSeaLevel_thenAboutEightAndAHalfMetersUp() {
        final double altitude = Barometry.altitudeMeters(101225.0, Barometry.STANDARD_SEA_LEVEL_PASCALS);

        assertEquals(8.3, altitude, 0.3);
    }

    @Test
    void givenHigherPressureThanReference_whenComputingAltitude_thenItIsBelow() {
        assertTrue(Barometry.altitudeMeters(101000.0, 100000.0) < 0);
    }

    @Test
    void givenKnownAltitudeOfAboutFiveKilometers_whenComputingFromHalfAtmosphere_thenInTheRightRange() {
        final double altitude = Barometry.altitudeMeters(50000.0, Barometry.STANDARD_SEA_LEVEL_PASCALS);

        assertTrue(altitude > 5400 && altitude < 5800, "altitude=" + altitude);
    }

    @Test
    void givenNonPositivePressure_whenComputingAltitude_thenItIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> Barometry.altitudeMeters(0, 100000.0));
        assertThrows(IllegalArgumentException.class, () -> Barometry.altitudeMeters(100000.0, -1));
    }
}
