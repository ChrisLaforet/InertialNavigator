package com.chrislaforetsoftware.calibration;

import com.chrislaforetsoftware.math.Vector3;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

/**
 * A gyroscope reads a small constant rate even when it is not turning (the zero-rate level, up to +/-3 deg/s for the
 * LSM6DSL).  Left alone it would be integrated into a steadily growing heading error.  This finds that bias while the
 * board is held still, so it can be subtracted from every later reading.
 * <p>
 * calibrated = raw - bias
 */
public class GyroCalibration {

    public static final int MINIMUM_SAMPLES = 100;

    /** Readings that vary more than this on any axis mean the board was moving, so the average would be meaningless. */
    public static final double MAXIMUM_STANDARD_DEVIATION_DPS = 0.5;

    public static final GyroCalibration IDENTITY = new GyroCalibration(Vector3.ZERO, Vector3.ZERO);

    private final Vector3 bias;
    private final Vector3 noise;

    public GyroCalibration(Vector3 bias, Vector3 noise) {
        this.bias = bias;
        this.noise = noise;
    }

    /** The reading, in degrees per second, when the sensor is not turning. */
    public Vector3 getBias() {
        return bias;
    }

    /** The standard deviation of the readings at rest, per axis, in degrees per second. */
    public Vector3 getNoise() {
        return noise;
    }

    public Vector3 apply(Vector3 raw) {
        return raw.minus(bias);
    }

    /**
     * Calculates the bias from rate readings (degrees per second) taken with the board held still.
     * Returns empty if there are too few readings or the board moved while they were taken.
     */
    public static Optional<GyroCalibration> fromSamples(List<Vector3> samples) {
        if (samples.size() < MINIMUM_SAMPLES) {
            return Optional.empty();
        }

        final Vector3 noise = VectorStatistics.standardDeviation(samples);
        final double largest = VectorStatistics.largestComponent(noise);
        if (Double.isNaN(largest) || largest > MAXIMUM_STANDARD_DEVIATION_DPS) {
            return Optional.empty();
        }
        return Optional.of(new GyroCalibration(VectorStatistics.mean(samples), noise));
    }

    public void save(Path path) throws IOException {
        final Properties properties = new Properties();
        CalibrationFile.putVector(properties, "bias", bias);
        CalibrationFile.putVector(properties, "noise", noise);
        CalibrationFile.write(path, properties, "Gyroscope calibration in degrees per second: calibrated = raw - bias");
    }

    public static GyroCalibration load(Path path) throws IOException {
        final Properties properties = CalibrationFile.read(path);
        return new GyroCalibration(
            CalibrationFile.getVector(properties, "bias", path),
            CalibrationFile.getVector(properties, "noise", path));
    }
}
