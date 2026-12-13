package com.chrislaforetsoftware.math;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Vector3Test {

    private static final double TOLERANCE = 1e-12;

    private static void assertVector(double x, double y, double z, Vector3 actual) {
        assertEquals(x, actual.getX(), TOLERANCE);
        assertEquals(y, actual.getY(), TOLERANCE);
        assertEquals(z, actual.getZ(), TOLERANCE);
    }

    @Test
    void givenTwoVectors_whenAddingAndSubtracting_thenComponentWise() {
        final Vector3 a = new Vector3(1, 2, 3);
        final Vector3 b = new Vector3(4, -5, 6);

        assertVector(5, -3, 9, a.plus(b));
        assertVector(-3, 7, -3, a.minus(b));
    }

    @Test
    void givenFactor_whenScaling_thenEveryComponentIsScaled() {
        assertVector(2, 4, 6, new Vector3(1, 2, 3).times(2));
    }

    @Test
    void givenTwoVectors_whenMultiplyingComponents_thenComponentWise() {
        assertVector(4, -10, 18, new Vector3(1, 2, 3).timesComponents(new Vector3(4, -5, 6)));
    }

    @Test
    void givenTwoVectors_whenTakingDotProduct_thenSumOfProducts() {
        assertEquals(12.0, new Vector3(1, 2, 3).dot(new Vector3(4, -5, 6)), TOLERANCE);
    }

    @Test
    void givenUnitAxes_whenTakingCrossProduct_thenRightHandRule() {
        assertVector(0, 0, 1, new Vector3(1, 0, 0).cross(new Vector3(0, 1, 0)));
        assertVector(1, 0, 0, new Vector3(0, 1, 0).cross(new Vector3(0, 0, 1)));
        assertVector(0, 1, 0, new Vector3(0, 0, 1).cross(new Vector3(1, 0, 0)));
        assertVector(0, 0, -1, new Vector3(0, 1, 0).cross(new Vector3(1, 0, 0)));
    }

    @Test
    void givenVector_whenTakingNorm_thenLength() {
        assertEquals(5.0, new Vector3(3, 4, 0).norm(), TOLERANCE);
        assertEquals(0.0, Vector3.ZERO.norm(), TOLERANCE);
    }

    @Test
    void givenVector_whenOperating_thenOriginalIsUnchanged() {
        final Vector3 a = new Vector3(1, 2, 3);

        a.plus(new Vector3(1, 1, 1));
        a.times(10);

        assertVector(1, 2, 3, a);
    }

    @Test
    void givenVector_whenConvertingToArray_thenComponentsInOrder() {
        final double[] values = new Vector3(1, 2, 3).toArray();

        assertEquals(3, values.length);
        assertEquals(1.0, values[0], TOLERANCE);
        assertEquals(2.0, values[1], TOLERANCE);
        assertEquals(3.0, values[2], TOLERANCE);
    }
}
