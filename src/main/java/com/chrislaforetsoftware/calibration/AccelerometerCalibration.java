package com.chrislaforetsoftware.calibration;

import com.chrislaforetsoftware.math.Vector3;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

/**
 * Corrects the accelerometer's zero-g offset (up to +/-40 mg for the LSM6DSL, which is enormous when integrated twice)
 * and its per axis gain.  Gravity is the reference: with an axis pointing straight up the sensor should read +1 g and
 * straight down -1 g.  Holding the board in all six positions gives, for each axis,
 * <ul>
 * <li>offset = (up reading + down reading) / 2</li>
 * <li>scale = 2 / (up reading - down reading)</li>
 * </ul>
 * calibrated = (raw - offset) * scale, per axis, in g.  Cross axis misalignment is not corrected.
 */
public class AccelerometerCalibration {

    /** The six ways the board can rest: which axis points up, and whether it is the positive or negative end. */
    public enum Pose {
        PlusXUp,
        MinusXUp,
        PlusYUp,
        MinusYUp,
        PlusZUp,
        MinusZUp
    }

    /** The axis carrying gravity must read at least this much (g), which allows a tilt of about 45 degrees. */
    public static final double MINIMUM_DOMINANT_G = 0.7;

    /** The other two axes must each read less than this (g), which rules out a position between two faces. */
    public static final double MAXIMUM_OTHER_G = 0.35;

    public static final AccelerometerCalibration IDENTITY = new AccelerometerCalibration(Vector3.ZERO, new Vector3(1.0, 1.0, 1.0));

    private final Vector3 offset;
    private final Vector3 scale;

    public AccelerometerCalibration(Vector3 offset, Vector3 scale) {
        this.offset = offset;
        this.scale = scale;
    }

    public Vector3 getOffset() {
        return offset;
    }

    public Vector3 getScale() {
        return scale;
    }

    public Vector3 apply(Vector3 raw) {
        return raw.minus(offset).timesComponents(scale);
    }

    /**
     * Works out which of the six positions an average (still) reading, in g, is: the axis carrying gravity.
     * Returns empty if no single axis dominates (the board is on an edge or corner, or moving).
     */
    public static Optional<Pose> classify(Vector3 reading) {
        final double[] values = reading.toArray();
        int dominant = 0;
        for (int axis = 1; axis < 3; axis++) {
            if (Math.abs(values[axis]) > Math.abs(values[dominant])) {
                dominant = axis;
            }
        }

        if (Math.abs(values[dominant]) < MINIMUM_DOMINANT_G) {
            return Optional.empty();
        }
        for (int axis = 0; axis < 3; axis++) {
            if (axis != dominant && Math.abs(values[axis]) > MAXIMUM_OTHER_G) {
                return Optional.empty();
            }
        }

        final boolean positive = values[dominant] > 0;
        switch (dominant) {
            case 0:
                return Optional.of(positive ? Pose.PlusXUp : Pose.MinusXUp);
            case 1:
                return Optional.of(positive ? Pose.PlusYUp : Pose.MinusYUp);
            default:
                return Optional.of(positive ? Pose.PlusZUp : Pose.MinusZUp);
        }
    }

    /**
     * Calculates the calibration from an average reading (in g) for each of the six positions.
     * Returns empty if any position is missing or a reading does not match its position.
     */
    public static Optional<AccelerometerCalibration> fromPoses(Map<Pose, Vector3> readings) {
        for (Pose pose : Pose.values()) {
            final Vector3 reading = readings.get(pose);
            if (reading == null || !classify(reading).equals(Optional.of(pose))) {
                return Optional.empty();
            }
        }

        final double[] plus = {
            readings.get(Pose.PlusXUp).getX(), readings.get(Pose.PlusYUp).getY(), readings.get(Pose.PlusZUp).getZ()};
        final double[] minus = {
            readings.get(Pose.MinusXUp).getX(), readings.get(Pose.MinusYUp).getY(), readings.get(Pose.MinusZUp).getZ()};

        final double[] offsets = new double[3];
        final double[] scales = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            final double span = plus[axis] - minus[axis];
            if (span <= 0.0) {
                return Optional.empty();
            }
            offsets[axis] = (plus[axis] + minus[axis]) / 2.0;
            scales[axis] = 2.0 / span;
        }
        return Optional.of(new AccelerometerCalibration(
            new Vector3(offsets[0], offsets[1], offsets[2]),
            new Vector3(scales[0], scales[1], scales[2])));
    }

    public void save(Path path) throws IOException {
        final Properties properties = new Properties();
        CalibrationFile.putVector(properties, "offset", offset);
        CalibrationFile.putVector(properties, "scale", scale);
        CalibrationFile.write(path, properties, "Accelerometer calibration in g: calibrated = (raw - offset) * scale");
    }

    public static AccelerometerCalibration load(Path path) throws IOException {
        final Properties properties = CalibrationFile.read(path);
        return new AccelerometerCalibration(
            CalibrationFile.getVector(properties, "offset", path),
            CalibrationFile.getVector(properties, "scale", path));
    }
}
