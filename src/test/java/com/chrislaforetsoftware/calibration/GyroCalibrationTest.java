package com.chrislaforetsoftware.calibration;

import com.chrislaforetsoftware.math.Vector3;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class GyroCalibrationTest {

    private static final Vector3 BIAS = new Vector3(1.2, -2.5, 0.4);

    /** Readings at rest: the bias plus noise that alternates by +/- amplitude, so the mean and deviation are exact. */
    private static List<Vector3> atRest(int count, Vector3 bias, double amplitude) {
        final List<Vector3> samples = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            final double noise = (index % 2 == 0) ? amplitude : -amplitude;
            samples.add(bias.plus(new Vector3(noise, noise, noise)));
        }
        return samples;
    }

    @Test
    void givenReadingsAtRest_whenCalibrating_thenBiasIsTheirAverage() {
        final GyroCalibration calibration = GyroCalibration.fromSamples(atRest(200, BIAS, 0.05)).get();

        assertEquals(1.2, calibration.getBias().getX(), 1e-9);
        assertEquals(-2.5, calibration.getBias().getY(), 1e-9);
        assertEquals(0.4, calibration.getBias().getZ(), 1e-9);
    }

    @Test
    void givenReadingsAtRest_whenCalibrating_thenNoiseIsTheirDeviation() {
        final GyroCalibration calibration = GyroCalibration.fromSamples(atRest(200, BIAS, 0.05)).get();

        assertEquals(0.05, calibration.getNoise().getX(), 1e-9);
        assertEquals(0.05, calibration.getNoise().getY(), 1e-9);
        assertEquals(0.05, calibration.getNoise().getZ(), 1e-9);
    }

    @Test
    void givenCalibration_whenApplying_thenBiasIsRemoved() {
        final GyroCalibration calibration = GyroCalibration.fromSamples(atRest(200, BIAS, 0.05)).get();

        final Vector3 corrected = calibration.apply(new Vector3(11.2, -2.5, 0.4));

        assertEquals(10.0, corrected.getX(), 1e-9);
        assertEquals(0.0, corrected.getY(), 1e-9);
        assertEquals(0.0, corrected.getZ(), 1e-9);
    }

    @Test
    void givenIdentity_whenApplying_thenReadingIsUnchanged() {
        assertEquals(3.0, GyroCalibration.IDENTITY.apply(new Vector3(3.0, 0, 0)).getX(), 0.0);
    }

    @Test
    void givenTooFewReadings_whenCalibrating_thenEmpty() {
        assertFalse(GyroCalibration.fromSamples(atRest(GyroCalibration.MINIMUM_SAMPLES - 1, BIAS, 0.05)).isPresent());
        assertFalse(GyroCalibration.fromSamples(new ArrayList<>()).isPresent());
    }

    @Test
    void givenBoardThatMoved_whenCalibrating_thenEmptyBecauseTheAverageWouldBeMeaningless() {
        final List<Vector3> samples = atRest(200, BIAS, 0.05);
        for (int index = 100; index < 140; index++) {
            samples.set(index, new Vector3(90.0, 0, 0));        // a turn in the middle of the recording
        }

        assertFalse(GyroCalibration.fromSamples(samples).isPresent());
    }

    @Test
    void givenNoiseJustInsideTheLimit_whenCalibrating_thenAccepted() {
        assertTrue(GyroCalibration.fromSamples(atRest(200, BIAS, GyroCalibration.MAXIMUM_STANDARD_DEVIATION_DPS - 0.01)).isPresent());
        assertFalse(GyroCalibration.fromSamples(atRest(200, BIAS, GyroCalibration.MAXIMUM_STANDARD_DEVIATION_DPS + 0.01)).isPresent());
    }

    @Test
    void givenCalibration_whenSavedAndLoaded_thenValuesAreKeptExactly() throws IOException {
        final Path file = Files.createTempFile("gyro-calibration", ".properties");
        try {
            final GyroCalibration saved = GyroCalibration.fromSamples(atRest(200, BIAS, 0.05)).get();
            saved.save(file);

            final GyroCalibration loaded = GyroCalibration.load(file);

            assertEquals(saved.getBias().getX(), loaded.getBias().getX(), 0.0);
            assertEquals(saved.getBias().getY(), loaded.getBias().getY(), 0.0);
            assertEquals(saved.getBias().getZ(), loaded.getBias().getZ(), 0.0);
            assertEquals(saved.getNoise().getX(), loaded.getNoise().getX(), 0.0);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void givenFileWithMissingValues_whenLoading_thenIOException() throws IOException {
        final Path file = Files.createTempFile("gyro-calibration", ".properties");
        try {
            Files.write(file, "biasX=1.0\n".getBytes());

            boolean failed = false;
            try {
                GyroCalibration.load(file);
            } catch (IOException e) {
                failed = true;
            }
            assertTrue(failed);
        } finally {
            Files.deleteIfExists(file);
        }
    }
}
