package com.chrislaforetsoftware.calibration;

import com.chrislaforetsoftware.device.ImuSample;
import com.chrislaforetsoftware.math.Vector3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StillnessDetectorTest {

    private static final int WINDOW = 20;

    private static StillnessDetector detector() {
        return new StillnessDetector(WINDOW, 0.01, 0.3, 0.1);
    }

    private static ImuSample resting(int index) {
        final double jitter = (index % 2 == 0) ? 0.001 : -0.001;      // a few mg of noise
        return new ImuSample(new Vector3(jitter, -jitter, 1.0 + jitter), new Vector3(0.02 * jitter * 100, 0.0, 0.0));
    }

    private static void feedResting(StillnessDetector detector, int count) {
        for (int index = 0; index < count; index++) {
            detector.add(resting(index));
        }
    }

    @Test
    void givenNoReadings_whenAsking_thenNotStill() {
        assertFalse(detector().isStill());
    }

    @Test
    void givenFewerReadingsThanTheWindow_whenAsking_thenNotStillYet() {
        final StillnessDetector detector = detector();

        feedResting(detector, WINDOW - 1);

        assertFalse(detector.isStill());
    }

    @Test
    void givenAFullWindowAtRest_whenAsking_thenStill() {
        final StillnessDetector detector = detector();

        feedResting(detector, WINDOW);

        assertTrue(detector.isStill());
    }

    @Test
    void givenBoardOnItsSide_whenAtRest_thenStillBecauseOnlyTheSizeOfGravityMatters() {
        final StillnessDetector detector = detector();

        for (int index = 0; index < WINDOW; index++) {
            detector.add(new ImuSample(new Vector3(0.0, -1.0, 0.0), Vector3.ZERO));
        }

        assertTrue(detector.isStill());
    }

    @Test
    void givenShaking_whenAsking_thenNotStill() {
        final StillnessDetector detector = detector();

        for (int index = 0; index < WINDOW; index++) {
            final double shake = (index % 2 == 0) ? 0.1 : -0.1;
            detector.add(new ImuSample(new Vector3(shake, 0.0, 1.0), Vector3.ZERO));
        }

        assertFalse(detector.isStill());
    }

    @Test
    void givenTurning_whenAsking_thenNotStill() {
        final StillnessDetector detector = detector();

        for (int index = 0; index < WINDOW; index++) {
            detector.add(new ImuSample(new Vector3(0.0, 0.0, 1.0), new Vector3(0.0, 0.0, 5.0 * index)));
        }

        assertFalse(detector.isStill());
    }

    @Test
    void givenSteadyAccelerationOtherThanGravity_whenAsking_thenNotStill() {
        final StillnessDetector detector = detector();

        for (int index = 0; index < WINDOW; index++) {
            detector.add(new ImuSample(new Vector3(0.5, 0.0, 1.0), Vector3.ZERO));        // pushed steadily: 1.12 g
        }

        assertFalse(detector.isStill());
    }

    @Test
    void givenFreeFall_whenAsking_thenNotStill() {
        final StillnessDetector detector = detector();

        for (int index = 0; index < WINDOW; index++) {
            detector.add(new ImuSample(Vector3.ZERO, Vector3.ZERO));
        }

        assertFalse(detector.isStill());
    }

    @Test
    void givenABumpThatHasLeftTheWindow_whenAsking_thenStillAgain() {
        final StillnessDetector detector = detector();
        feedResting(detector, WINDOW);
        detector.add(new ImuSample(new Vector3(2.0, 0.0, 1.0), new Vector3(100.0, 0.0, 0.0)));
        assertFalse(detector.isStill());

        feedResting(detector, WINDOW);

        assertTrue(detector.isStill());
    }

    @Test
    void givenReset_whenAsking_thenNotStillUntilTheWindowFillsAgain() {
        final StillnessDetector detector = detector();
        feedResting(detector, WINDOW);

        detector.reset();

        assertFalse(detector.isStill());
        feedResting(detector, WINDOW);
        assertTrue(detector.isStill());
    }

    @Test
    void givenDefaults_whenCreated_thenUsableWithoutArguments() {
        final StillnessDetector detector = new StillnessDetector();

        feedResting(detector, StillnessDetector.DEFAULT_WINDOW_SIZE);

        assertTrue(detector.isStill());
    }
}
