package com.chrislaforetsoftware.device;

import com.diozero.api.I2CSMBusInterface;

/**
 * Adapts a diozero I2C device to the I2CBus interface.
 * <p>
 * diozero puts the register FIRST: writeByteData(register, value).  The parameter is typed as the SMBus interface
 * rather than I2CDevice on purpose: I2CDevice also has writeByteData(int, int), which silently accepts the arguments
 * the wrong way round (a byte widens to an int), whereas the interface declares only (int, byte) so a swapped call
 * does not compile.
 */
public class DiozeroI2CBus implements I2CBus {

    private I2CSMBusInterface device;

    public DiozeroI2CBus(I2CSMBusInterface device) {
        this.device = device;
    }

    @Override
    public byte readByteData(int register) {
        return device.readByteData(register);
    }

    @Override
    public void writeByteData(byte value, int register) {
        device.writeByteData(register, value);
    }
}
