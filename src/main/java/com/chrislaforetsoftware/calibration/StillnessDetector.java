package com.chrislaforetsoftware.calibration;

import com.chrislaforetsoftware.device.ImuSample;
import com.chrislaforetsoftware.math.Vector3;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides from the most recent readings whether the board is standing still: nothing is shaking it, it is not turning,
 * and the accelerometer reads gravity and nothing else.  Used to pick the moments to calibrate, and later for
 * zero-velocity updates.
 * <p>
 * A board turning at a perfectly constant rate would have no variation in the gyro readings, but it would also be
 * shaking the accelerometer, so both are checked.
 */
public class StillnessDetector {

    public static final int DEFAULT_WINDOW_SIZE = 50;                   // half a second at 104 Hz
    public static final double DEFAULT_MAXIMUM_ACCELERATION_DEVIATION_G = 0.01;
    public static final double DEFAULT_MAXIMUM_ANGULAR_RATE_DEVIATION_DPS = 0.3;
    public static final double DEFAULT_GRAVITY_TOLERANCE_G = 0.1;

    private final int windowSize;
    private final double maximumAccelerationDeviationG;
    private final double maximumAngularRateDeviationDps;
    private final double gravityToleranceG;
    private final List<Vector3> accelerations = new ArrayList<>();
    private final List<Vector3> angularRates = new ArrayList<>();

    public StillnessDetector() {
        this(DEFAULT_WINDOW_SIZE, DEFAULT_MAXIMUM_ACCELERATION_DEVIATION_G,
            DEFAULT_MAXIMUM_ANGULAR_RATE_DEVIATION_DPS, DEFAULT_GRAVITY_TOLERANCE_G);
    }

    public StillnessDetector(int windowSize, double maximumAccelerationDeviationG,
                             double maximumAngularRateDeviationDps, double gravityToleranceG) {
        this.windowSize = windowSize;
        this.maximumAccelerationDeviationG = maximumAccelerationDeviationG;
        this.maximumAngularRateDeviationDps = maximumAngularRateDeviationDps;
        this.gravityToleranceG = gravityToleranceG;
    }

    public void add(ImuSample sample) {
        accelerations.add(sample.getAcceleration());
        angularRates.add(sample.getAngularRate());
        if (accelerations.size() > windowSize) {
            accelerations.remove(0);
            angularRates.remove(0);
        }
    }

    public void reset() {
        accelerations.clear();
        angularRates.clear();
    }

    /** True once a full window of readings has been seen and all of them are consistent with standing still. */
    public boolean isStill() {
        if (accelerations.size() < windowSize) {
            return false;
        }
        if (VectorStatistics.largestComponent(VectorStatistics.standardDeviation(accelerations)) > maximumAccelerationDeviationG) {
            return false;
        }
        if (VectorStatistics.largestComponent(VectorStatistics.standardDeviation(angularRates)) > maximumAngularRateDeviationDps) {
            return false;
        }
        return Math.abs(VectorStatistics.mean(accelerations).norm() - 1.0) <= gravityToleranceG;
    }
}
