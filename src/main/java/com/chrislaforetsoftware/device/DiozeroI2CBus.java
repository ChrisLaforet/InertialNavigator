package com.chrislaforetsoftware.device;

import com.diozero.api.I2CDevice;

/**
 * Adapts a diozero I2CDevice to the I2CBus interface.
 */
public class DiozeroI2CBus implements I2CBus {

    private I2CDevice device;

    public DiozeroI2CBus(I2CDevice device) {
        this.device = device;
    }

    @Override
    public byte readByteData(int register) {
        return device.readByteData(register);
    }

    @Override
    public void writeByteData(byte value, int register) {
        device.writeByteData(value, register);
    }
}
