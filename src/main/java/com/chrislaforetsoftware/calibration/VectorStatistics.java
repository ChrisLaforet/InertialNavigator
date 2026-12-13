package com.chrislaforetsoftware.calibration;

import com.chrislaforetsoftware.math.Vector3;

import java.util.List;

/**
 * Mean and standard deviation of a list of vectors, per axis.
 */
final class VectorStatistics {

    private VectorStatistics() {
        // maintains this class as a static class
    }

    static Vector3 mean(List<Vector3> samples) {
        double x = 0.0;
        double y = 0.0;
        double z = 0.0;
        for (Vector3 sample : samples) {
            x += sample.getX();
            y += sample.getY();
            z += sample.getZ();
        }
        final double count = samples.size();
        return new Vector3(x / count, y / count, z / count);
    }

    /** The population standard deviation of each axis. */
    static Vector3 standardDeviation(List<Vector3> samples) {
        final Vector3 mean = mean(samples);
        double x = 0.0;
        double y = 0.0;
        double z = 0.0;
        for (Vector3 sample : samples) {
            final Vector3 difference = sample.minus(mean);
            x += difference.getX() * difference.getX();
            y += difference.getY() * difference.getY();
            z += difference.getZ() * difference.getZ();
        }
        final double count = samples.size();
        return new Vector3(Math.sqrt(x / count), Math.sqrt(y / count), Math.sqrt(z / count));
    }

    static double largestComponent(Vector3 vector) {
        return Math.max(Math.abs(vector.getX()), Math.max(Math.abs(vector.getY()), Math.abs(vector.getZ())));
    }
}
