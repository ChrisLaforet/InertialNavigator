package com.chrislaforetsoftware.device;

import com.diozero.api.I2CDevice;

public abstract class I2CBuilder {

    private I2CDevice device;
    private I2CBus bus;
    private int address;

    public I2CBuilder(int busNumber, int address) {
        this.address = address;
        I2CDevice.Builder builder = I2CDevice.builder(address).setController(busNumber);
        device = builder.build();
        bus = new DiozeroI2CBus(device);
    }

    /**
     * Used by unit tests (and any future simulated hardware) to supply a bus without a real device.
     */
    protected I2CBuilder(I2CBus bus, int address) {
        this.address = address;
        this.bus = bus;
    }

    public abstract String getDeviceName();

    public String getDetails() {
        final StringBuffer sb = new StringBuffer();
        sb.append("Device type=")
            .append(getDeviceName() + "\r\n");
        if (device == null) {
            sb.append("Address = ")
                .append(address)
                .append(" (0x" + Integer.toHexString(address) + ")\r\n")
                .append("Controller = simulated bus\r\n");
            return sb.toString();
        }
        sb.append("AddressSize = ")
            .append(device.getAddressSize() + "\r\n")
            .append("Address = ")
            .append(device.getAddress())
            .append(" (0x" + Integer.toHexString(device.getAddress()) + ")\r\n")
            .append("Controller = ")
            .append(device.getController() + "\r\n")
            .append("Byte order = ")
            .append(device.getByteOrder().toString() + "\r\n");
        return sb.toString();
    }

    public void sleepFor(long msec) {
        try {
            Thread.sleep(msec);
        } catch (InterruptedException ie) {
            // do nothing for now
        }
    }

    public byte readByteFrom(int register) {
        return bus.readByteData(register);
    }

    public void writeByteTo(byte value, int register) {
        bus.writeByteData(value, register);
    }

    public void writeBytesTo(byte[] values, int length, int register) {
        for (int offset = 0; offset < length; offset++) {
            bus.writeByteData(values[offset], register);
        }
    }

    /**
     * Reads length consecutive registers starting at register.
     */
    public byte[] readBytesFrom(int register, int length) {
        final byte[] values = new byte[length];
        for (int offset = 0; offset < length; offset++) {
            values[offset] = readByteFrom(register + offset);
        }
        return values;
    }

    // Little endian: the low byte is at register, the high byte at register + 1

    public int readUnsignedInt16From(int register) {
        final byte lsb = readByteFrom(register);
        final byte msb = readByteFrom(register + 0x1);
        return I2CSupport.toUnsignedInt16(lsb, msb);
    }

    public int readSignedInt16From(int register) {
        final byte lsb = readByteFrom(register);
        final byte msb = readByteFrom(register + 0x1);
        return I2CSupport.toSignedInt16(lsb, msb);
    }

    public long readUnsignedInt32From(int register) {
        final byte b0 = readByteFrom(register);       // lsb
        final byte b1 = readByteFrom(register + 0x1);
        final byte b2 = readByteFrom(register + 0x2);
        final byte b3 = readByteFrom(register + 0x3);     // msb
        return I2CSupport.toUnsignedInt32(b0, b1, b2, b3);
    }

    public long readSignedInt32From(int register) {
        final byte b0 = readByteFrom(register);       // lsb
        final byte b1 = readByteFrom(register + 0x1);
        final byte b2 = readByteFrom(register + 0x2);
        final byte b3 = readByteFrom(register + 0x3);     // msb
        return I2CSupport.toSignedInt32(b0, b1, b2, b3);
    }
}
