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

class MagnetometerCalibrationTest {

    private static final double FIELD = 0.5;                                // gauss, a typical Earth field
    private static final Vector3 HARD_IRON = new Vector3(0.15, -0.30, 0.40);
    private static final Vector3 SOFT_IRON = new Vector3(1.2, 0.8, 1.0);    // each axis reads too big or too small
    private static final double TOLERANCE = 1e-9;

    /**
     * Readings from a sensor turned through every orientation: points on a sphere (including the six axis
     * extremes), squashed by the soft iron factors and shifted by the hard iron offset.
     */
    private static List<Vector3> distortedSphere(int count, Vector3 hardIron, Vector3 softIron) {
        final List<Vector3> unit = new ArrayList<>();
        unit.add(new Vector3(1, 0, 0));
        unit.add(new Vector3(-1, 0, 0));
        unit.add(new Vector3(0, 1, 0));
        unit.add(new Vector3(0, -1, 0));
        unit.add(new Vector3(0, 0, 1));
        unit.add(new Vector3(0, 0, -1));
        final double goldenAngle = Math.PI * (3.0 - Math.sqrt(5.0));
        for (int index = 0; index < count; index++) {
            final double z = 1.0 - 2.0 * (index + 0.5) / count;
            final double radius = Math.sqrt(1.0 - z * z);
            final double angle = goldenAngle * index;
            unit.add(new Vector3(radius * Math.cos(angle), radius * Math.sin(angle), z));
        }

        final List<Vector3> samples = new ArrayList<>();
        for (Vector3 point : unit) {
            samples.add(point.times(FIELD).timesComponents(softIron).plus(hardIron));
        }
        return samples;
    }

    @Test
    void givenDistortedSphere_whenCalibrating_thenRecoversTheOffset() {
        final MagnetometerCalibration calibration = MagnetometerCalibration.fromSamples(distortedSphere(400, HARD_IRON, SOFT_IRON)).get();

        assertEquals(0.15, calibration.getOffset().getX(), 1e-6);
        assertEquals(-0.30, calibration.getOffset().getY(), 1e-6);
        assertEquals(0.40, calibration.getOffset().getZ(), 1e-6);
    }

    @Test
    void givenDistortedSphere_whenCalibrating_thenRecoversTheScale() {
        final MagnetometerCalibration calibration = MagnetometerCalibration.fromSamples(distortedSphere(400, HARD_IRON, SOFT_IRON)).get();

        // half ranges are 0.6, 0.4, 0.5, so the average is 0.5
        assertEquals(0.5 / 0.6, calibration.getScale().getX(), 1e-6);
        assertEquals(0.5 / 0.4, calibration.getScale().getY(), 1e-6);
        assertEquals(1.0, calibration.getScale().getZ(), 1e-6);
    }

    @Test
    void givenDistortedSphere_whenApplyingCalibration_thenEveryReadingHasTheSameMagnitude() {
        final List<Vector3> samples = distortedSphere(400, HARD_IRON, SOFT_IRON);
        final MagnetometerCalibration calibration = MagnetometerCalibration.fromSamples(samples).get();

        for (Vector3 sample : samples) {
            assertEquals(FIELD, calibration.apply(sample).norm(), 1e-9);
        }
    }

    @Test
    void givenDistortedSphere_whenMeasuringSpread_thenCalibrationRemovesIt() {
        final List<Vector3> samples = distortedSphere(400, HARD_IRON, SOFT_IRON);
        final MagnetometerCalibration calibration = MagnetometerCalibration.fromSamples(samples).get();

        assertTrue(MagnetometerCalibration.IDENTITY.spread(samples) > 0.2);
        assertEquals(0.0, calibration.spread(samples), 1e-9);
    }

    @Test
    void givenPerfectSensor_whenCalibrating_thenOffsetIsZeroAndScaleIsOne() {
        final MagnetometerCalibration calibration = MagnetometerCalibration.fromSamples(
            distortedSphere(400, Vector3.ZERO, new Vector3(1, 1, 1))).get();

        assertEquals(0.0, calibration.getOffset().norm(), 1e-9);
        assertEquals(1.0, calibration.getScale().getX(), 1e-9);
        assertEquals(1.0, calibration.getScale().getY(), 1e-9);
        assertEquals(1.0, calibration.getScale().getZ(), 1e-9);
    }

    @Test
    void givenIdentity_whenApplying_thenReadingIsUnchanged() {
        final Vector3 reading = new Vector3(0.1, -0.2, 0.3);

        final Vector3 result = MagnetometerCalibration.IDENTITY.apply(reading);

        assertEquals(0.1, result.getX(), TOLERANCE);
        assertEquals(-0.2, result.getY(), TOLERANCE);
        assertEquals(0.3, result.getZ(), TOLERANCE);
    }

    @Test
    void givenTooFewSamples_whenCalibrating_thenEmpty() {
        final List<Vector3> samples = distortedSphere(400, HARD_IRON, SOFT_IRON).subList(0, MagnetometerCalibration.MINIMUM_SAMPLES - 1);

        assertFalse(MagnetometerCalibration.fromSamples(samples).isPresent());
        assertFalse(MagnetometerCalibration.fromSamples(new ArrayList<>()).isPresent());
    }

    @Test
    void givenBoardOnlyTurnedFlat_whenCalibrating_thenEmptyBecauseZWasNeverExercised() {
        final List<Vector3> samples = new ArrayList<>();
        for (int index = 0; index < 360; index++) {
            final double angle = Math.toRadians(index);
            samples.add(new Vector3(FIELD * Math.cos(angle), FIELD * Math.sin(angle), 0.4));
        }

        assertFalse(MagnetometerCalibration.fromSamples(samples).isPresent());
    }

    @Test
    void givenSensorThatNeverMoved_whenCalibrating_thenEmpty() {
        final List<Vector3> samples = new ArrayList<>();
        for (int index = 0; index < 200; index++) {
            samples.add(new Vector3(0.1, 0.2, 0.3));
        }

        assertFalse(MagnetometerCalibration.fromSamples(samples).isPresent());
    }

    @Test
    void givenNotANumberReading_whenCalibrating_thenEmpty() {
        final List<Vector3> samples = distortedSphere(400, HARD_IRON, SOFT_IRON);
        samples.add(new Vector3(Double.NaN, 0, 0));

        assertFalse(MagnetometerCalibration.fromSamples(samples).isPresent());
    }

    @Test
    void givenNoSamples_whenMeasuringSpread_thenZero() {
        assertEquals(0.0, MagnetometerCalibration.IDENTITY.spread(new ArrayList<>()), TOLERANCE);
    }

    @Test
    void givenCalibration_whenSavedAndLoaded_thenValuesAreKeptExactly() throws IOException {
        final Path file = Files.createTempFile("magnetometer-calibration", ".properties");
        try {
            final MagnetometerCalibration saved = MagnetometerCalibration.fromSamples(distortedSphere(400, HARD_IRON, SOFT_IRON)).get();
            saved.save(file);

            final MagnetometerCalibration loaded = MagnetometerCalibration.load(file);

            assertEquals(saved.getOffset().getX(), loaded.getOffset().getX(), 0.0);
            assertEquals(saved.getOffset().getY(), loaded.getOffset().getY(), 0.0);
            assertEquals(saved.getOffset().getZ(), loaded.getOffset().getZ(), 0.0);
            assertEquals(saved.getScale().getX(), loaded.getScale().getX(), 0.0);
            assertEquals(saved.getScale().getY(), loaded.getScale().getY(), 0.0);
            assertEquals(saved.getScale().getZ(), loaded.getScale().getZ(), 0.0);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void givenFileWithMissingOrBadValues_whenLoading_thenIOException() throws IOException {
        final Path file = Files.createTempFile("magnetometer-calibration", ".properties");
        try {
            Files.write(file, "offsetX=0.1\noffsetY=oops\n".getBytes());

            boolean failed = false;
            try {
                MagnetometerCalibration.load(file);
            } catch (IOException e) {
                failed = true;
            }
            assertTrue(failed);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void givenMissingFile_whenLoading_thenIOException() {
        boolean failed = false;
        try {
            MagnetometerCalibration.load(java.nio.file.Paths.get("does-not-exist.properties"));
        } catch (IOException e) {
            failed = true;
        }
        assertTrue(failed);
    }
}
