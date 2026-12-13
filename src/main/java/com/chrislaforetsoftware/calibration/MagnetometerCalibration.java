package com.chrislaforetsoftware.calibration;

import com.chrislaforetsoftware.math.Vector3;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

/**
 * Corrects a magnetometer for the two errors that come from the board it is mounted on:
 * <ul>
 * <li>hard iron: nearby magnets and currents add a constant offset to every reading;</li>
 * <li>soft iron: nearby iron bends the field, so each axis reads too large or too small.</li>
 * </ul>
 * Turning the sensor through every orientation should trace a sphere centered on the origin.  With these errors it
 * traces an off-center ellipsoid.  This class finds the center (offset) and a per axis scale that makes it a sphere
 * again.  It handles the common case of an ellipsoid lined up with the sensor axes; it does not correct a tilted
 * ellipsoid.
 * <p>
 * calibrated = (raw - offset) * scale, per axis.
 */
public class MagnetometerCalibration {

    public static final int MINIMUM_SAMPLES = 100;

    /** The smallest axis must have at least this fraction of the range of the largest, or the sensor was not turned enough. */
    public static final double MINIMUM_AXIS_RANGE_RATIO = 0.4;

    public static final MagnetometerCalibration IDENTITY = new MagnetometerCalibration(Vector3.ZERO, new Vector3(1.0, 1.0, 1.0));

    private final Vector3 offset;
    private final Vector3 scale;

    public MagnetometerCalibration(Vector3 offset, Vector3 scale) {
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
     * Calculates a calibration from readings taken while turning the sensor through every orientation.
     * Returns empty if there are too few samples or an axis was barely exercised.
     * The method uses the extremes seen on each axis, so one wild reading will spoil it: drop saturated or
     * obviously bad samples first.
     */
    public static Optional<MagnetometerCalibration> fromSamples(List<Vector3> samples) {
        if (samples.size() < MINIMUM_SAMPLES) {
            return Optional.empty();
        }

        final double[] minimum = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
        final double[] maximum = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (Vector3 sample : samples) {
            final double[] values = {sample.getX(), sample.getY(), sample.getZ()};
            for (int axis = 0; axis < 3; axis++) {
                if (Double.isNaN(values[axis]) || Double.isInfinite(values[axis])) {
                    return Optional.empty();
                }
                minimum[axis] = Math.min(minimum[axis], values[axis]);
                maximum[axis] = Math.max(maximum[axis], values[axis]);
            }
        }

        final double[] center = new double[3];
        final double[] halfRange = new double[3];
        double largestHalfRange = 0.0;
        double smallestHalfRange = Double.MAX_VALUE;
        for (int axis = 0; axis < 3; axis++) {
            center[axis] = (maximum[axis] + minimum[axis]) / 2.0;
            halfRange[axis] = (maximum[axis] - minimum[axis]) / 2.0;
            largestHalfRange = Math.max(largestHalfRange, halfRange[axis]);
            smallestHalfRange = Math.min(smallestHalfRange, halfRange[axis]);
        }

        if (largestHalfRange <= 0.0 || smallestHalfRange < largestHalfRange * MINIMUM_AXIS_RANGE_RATIO) {
            return Optional.empty();
        }

        final double averageHalfRange = (halfRange[0] + halfRange[1] + halfRange[2]) / 3.0;
        return Optional.of(new MagnetometerCalibration(
            new Vector3(center[0], center[1], center[2]),
            new Vector3(averageHalfRange / halfRange[0], averageHalfRange / halfRange[1], averageHalfRange / halfRange[2])));
    }

    /**
     * How far from a perfect sphere the calibrated samples are: the standard deviation of their magnitude as a
     * fraction of the mean magnitude.  0 is a perfect sphere.  Values under about 0.05 are good for a hobby sensor.
     */
    public double spread(List<Vector3> samples) {
        if (samples.isEmpty()) {
            return 0.0;
        }

        double sum = 0.0;
        for (Vector3 sample : samples) {
            sum += apply(sample).norm();
        }
        final double mean = sum / samples.size();
        if (mean == 0.0) {
            return 0.0;
        }

        double squares = 0.0;
        for (Vector3 sample : samples) {
            final double difference = apply(sample).norm() - mean;
            squares += difference * difference;
        }
        return Math.sqrt(squares / samples.size()) / mean;
    }

    public void save(Path path) throws IOException {
        final Properties properties = new Properties();
        properties.setProperty("offsetX", Double.toString(offset.getX()));
        properties.setProperty("offsetY", Double.toString(offset.getY()));
        properties.setProperty("offsetZ", Double.toString(offset.getZ()));
        properties.setProperty("scaleX", Double.toString(scale.getX()));
        properties.setProperty("scaleY", Double.toString(scale.getY()));
        properties.setProperty("scaleZ", Double.toString(scale.getZ()));
        try (OutputStream output = Files.newOutputStream(path)) {
            properties.store(output, "Magnetometer calibration: calibrated = (raw - offset) * scale");
        }
    }

    public static MagnetometerCalibration load(Path path) throws IOException {
        final Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(path)) {
            properties.load(input);
        }
        try {
            return new MagnetometerCalibration(
                new Vector3(number(properties, "offsetX"), number(properties, "offsetY"), number(properties, "offsetZ")),
                new Vector3(number(properties, "scaleX"), number(properties, "scaleY"), number(properties, "scaleZ")));
        } catch (NumberFormatException e) {
            throw new IOException("Not a magnetometer calibration file: " + path, e);
        }
    }

    private static double number(Properties properties, String key) {
        final String value = properties.getProperty(key);
        if (value == null) {
            throw new NumberFormatException("missing " + key);
        }
        return Double.parseDouble(value);
    }
}
