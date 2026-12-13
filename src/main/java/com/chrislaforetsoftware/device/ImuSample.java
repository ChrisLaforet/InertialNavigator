package com.chrislaforetsoftware.device;

import com.chrislaforetsoftware.math.Vector3;

/**
 * One reading of the gyroscope and accelerometer, in the sensor frame.
 */
public class ImuSample {

    private final Vector3 acceleration;         // g
    private final Vector3 angularRate;          // degrees per second

    public ImuSample(Vector3 acceleration, Vector3 angularRate) {
        this.acceleration = acceleration;
        this.angularRate = angularRate;
    }

    /** Acceleration in g, including gravity: a board at rest reads 1 g upward on whichever axis points up. */
    public Vector3 getAcceleration() {
        return acceleration;
    }

    /** Angular rate in degrees per second. */
    public Vector3 getAngularRate() {
        return angularRate;
    }
}
