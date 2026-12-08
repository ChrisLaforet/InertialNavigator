package com.chrislaforetsoftware.device;

/**
 * The minimal register-level view of an I2C device that the rest of the code needs.
 * Keeping this small lets the device classes be unit tested with a fake instead of a Pi.
 */
public interface I2CBus {

    byte readByteData(int register);

    void writeByteData(byte value, int register);
}
