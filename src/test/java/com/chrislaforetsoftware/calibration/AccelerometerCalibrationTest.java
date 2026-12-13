package com.chrislaforetsoftware.calibration;

import com.chrislaforetsoftware.calibration.AccelerometerCalibration.Pose;
import com.chrislaforetsoftware.math.Vector3;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AccelerometerCalibrationTest {

    // a sensor that reads raw = true * gain + offset on each axis
    private static final Vector3 OFFSET = new Vector3(0.02, -0.03, 0.04);
    private static final Vector3 GAIN = new Vector3(1.01, 0.99, 1.02);

    private static Vector3 trueReading(Pose pose) {
        switch (pose) {
            case PlusXUp:
                return new Vector3(1, 0, 0);
            case MinusXUp:
                return new Vector3(-1, 0, 0);
            case PlusYUp:
                return new Vector3(0, 1, 0);
            case MinusYUp:
                return new Vector3(0, -1, 0);
            case PlusZUp:
                return new Vector3(0, 0, 1);
            default:
                return new Vector3(0, 0, -1);
        }
    }

    private static Map<Pose, Vector3> sixPoses(Vector3 gain, Vector3 offset) {
        final Map<Pose, Vector3> readings = new EnumMap<>(Pose.class);
        for (Pose pose : Pose.values()) {
            readings.put(pose, trueReading(pose).timesComponents(gain).plus(offset));
        }
        return readings;
    }

    @Test
    void givenSixPositions_whenCalibrating_thenRecoversTheOffset() {
        final AccelerometerCalibration calibration = AccelerometerCalibration.fromPoses(sixPoses(GAIN, OFFSET)).get();

        assertEquals(0.02, calibration.getOffset().getX(), 1e-9);
        assertEquals(-0.03, calibration.getOffset().getY(), 1e-9);
        assertEquals(0.04, calibration.getOffset().getZ(), 1e-9);
    }

    @Test
    void givenSixPositions_whenCalibrating_thenRecoversTheScale() {
        final AccelerometerCalibration calibration = AccelerometerCalibration.fromPoses(sixPoses(GAIN, OFFSET)).get();

        assertEquals(1.0 / 1.01, calibration.getScale().getX(), 1e-9);
        assertEquals(1.0 / 0.99, calibration.getScale().getY(), 1e-9);
        assertEquals(1.0 / 1.02, calibration.getScale().getZ(), 1e-9);
    }

    @Test
    void givenCalibration_whenApplyingToEachPosition_thenReadsExactlyOneG() {
        final Map<Pose, Vector3> readings = sixPoses(GAIN, OFFSET);
        final AccelerometerCalibration calibration = AccelerometerCalibration.fromPoses(readings).get();

        for (Pose pose : Pose.values()) {
            final Vector3 corrected = calibration.apply(readings.get(pose));
            final Vector3 expected = trueReading(pose);
            assertEquals(expected.getX(), corrected.getX(), 1e-9);
            assertEquals(expected.getY(), corrected.getY(), 1e-9);
            assertEquals(expected.getZ(), corrected.getZ(), 1e-9);
        }
    }

    @Test
    void givenPerfectSensor_whenCalibrating_thenOffsetIsZeroAndScaleIsOne() {
        final AccelerometerCalibration calibration = AccelerometerCalibration.fromPoses(sixPoses(new Vector3(1, 1, 1), Vector3.ZERO)).get();

        assertEquals(0.0, calibration.getOffset().norm(), 1e-12);
        assertEquals(1.0, calibration.getScale().getX(), 1e-12);
    }

    @Test
    void givenAPositionMissing_whenCalibrating_thenEmpty() {
        final Map<Pose, Vector3> readings = sixPoses(GAIN, OFFSET);
        readings.remove(Pose.MinusZUp);

        assertFalse(AccelerometerCalibration.fromPoses(readings).isPresent());
    }

    @Test
    void givenAReadingFiledUnderTheWrongPosition_whenCalibrating_thenEmpty() {
        final Map<Pose, Vector3> readings = sixPoses(GAIN, OFFSET);
        readings.put(Pose.PlusXUp, readings.get(Pose.PlusYUp));

        assertFalse(AccelerometerCalibration.fromPoses(readings).isPresent());
    }

    @Test
    void givenBoardAtRestOnEachFace_whenClassifying_thenTheAxisCarryingGravityIsFound() {
        for (Pose pose : Pose.values()) {
            assertEquals(Optional.of(pose), AccelerometerCalibration.classify(sixPoses(GAIN, OFFSET).get(pose)));
        }
    }

    @Test
    void givenSlightTilt_whenClassifying_thenStillTheSameFace() {
        // about 15 degrees off flat
        assertEquals(Optional.of(Pose.PlusZUp), AccelerometerCalibration.classify(new Vector3(0.26, 0.0, 0.97)));
        assertEquals(Optional.of(Pose.MinusYUp), AccelerometerCalibration.classify(new Vector3(0.1, -0.99, -0.2)));
    }

    @Test
    void givenBoardOnAnEdgeOrCorner_whenClassifying_thenEmpty() {
        assertFalse(AccelerometerCalibration.classify(new Vector3(0.707, 0.0, 0.707)).isPresent());          // 45 degrees
        assertFalse(AccelerometerCalibration.classify(new Vector3(0.58, 0.58, 0.58)).isPresent());           // a corner
    }

    @Test
    void givenNotEnoughGravity_whenClassifying_thenEmpty() {
        assertFalse(AccelerometerCalibration.classify(new Vector3(0.0, 0.0, 0.0)).isPresent());               // free fall
        assertFalse(AccelerometerCalibration.classify(new Vector3(0.0, 0.0, 0.5)).isPresent());
    }

    @Test
    void givenCalibration_whenSavedAndLoaded_thenValuesAreKeptExactly() throws IOException {
        final Path file = Files.createTempFile("accelerometer-calibration", ".properties");
        try {
            final AccelerometerCalibration saved = AccelerometerCalibration.fromPoses(sixPoses(GAIN, OFFSET)).get();
            saved.save(file);

            final AccelerometerCalibration loaded = AccelerometerCalibration.load(file);

            assertEquals(saved.getOffset().getZ(), loaded.getOffset().getZ(), 0.0);
            assertEquals(saved.getScale().getX(), loaded.getScale().getX(), 0.0);
            assertEquals(saved.getScale().getY(), loaded.getScale().getY(), 0.0);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void givenFileThatIsNotACalibration_whenLoading_thenIOException() throws IOException {
        final Path file = Files.createTempFile("accelerometer-calibration", ".properties");
        try {
            Files.write(file, "offsetX=abc\n".getBytes());

            boolean failed = false;
            try {
                AccelerometerCalibration.load(file);
            } catch (IOException e) {
                failed = true;
            }
            assertTrue(failed);
        } finally {
            Files.deleteIfExists(file);
        }
    }
}
