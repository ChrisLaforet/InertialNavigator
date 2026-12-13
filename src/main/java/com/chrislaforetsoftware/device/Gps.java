package com.chrislaforetsoftware.device;

import com.chrislaforetsoftware.device.ublox.Checksum;

import java.util.Arrays;

public class Gps extends I2CBuilder implements GpsPort {

    public static final int DDC_NUMBER_BYTES_AVAILABLE_MSB = 0xfd;
    public static final int DDC_NUMBER_BYTES_AVAILABLE_LSB = 0xfe;
    public static final int DDC_DATASTREAM = 0xff;

    public static final int DDC_WRITE_ADDRESS = 0xff;

    public static final byte PORT_CONFIG_BYTE_0 = (byte)0xb5;
    public static final byte PORT_CONFIG_BYTE_1 = (byte)0x62;
    public static final byte PORT_CONFIG_CLASS = (byte)0x6;
    public static final byte PORT_CONFIG_ID = 0;
    private static final int PORT_CONFIG_MESSAGE_LENGTH = 1;
    private static final int PORT_CONFIG_TOTAL_MESSAGE_LENGTH = PORT_CONFIG_MESSAGE_LENGTH + 8;

    private static final long HALF_SECOND = 500;

    public static final byte NOTHING_TO_READ = (byte)0xff;

    public Gps(int busNumber, int address) {
        super(busNumber, address);
        // configure() is not called here: the receiver already streams NMEA over DDC, and the reply to the
        // port poll would arrive mixed into that stream.  Call it explicitly when the port needs changing.
    }

    /**
     * The count is big endian: 0xfd holds the high byte and 0xfe the low byte.
     */
    @Override
    public int readBytesAvailable() {
        final byte msb = readByteFrom(DDC_NUMBER_BYTES_AVAILABLE_MSB);
        final byte lsb = readByteFrom(DDC_NUMBER_BYTES_AVAILABLE_LSB);
        return I2CSupport.toUnsignedInt16(lsb, msb);
    }

    /**
     * Every read of the data stream register returns the next byte the receiver has to send.
     * If the bus fails part way through, the bytes already taken from the receiver are returned (they have
     * left the receiver's buffer, so throwing them away would lose them for good).  The failure is only
     * reported when nothing at all could be read.
     */
    @Override
    public byte[] readStream(int count) {
        final byte[] values = new byte[count];
        int offset = 0;
        try {
            for (; offset < count; offset++) {
                values[offset] = readByteFrom(DDC_DATASTREAM);
            }
        } catch (RuntimeException e) {
            if (offset == 0) {
                throw e;
            }
            return Arrays.copyOf(values, offset);
        }
        return values;
    }

    /**
     * Used by unit tests to supply a simulated bus.
     */
    protected Gps(I2CBus bus, int address) {
        super(bus, address);
    }

    public String getDeviceName() {
        return "GPS";
    }



    public void configure() {
        // send 0xff to wake up
        writeByteTo((byte)0xff, DDC_WRITE_ADDRESS);

        // wait 1/2 sec
        sleepFor(HALF_SECOND);

        // send configuration
        byte[] messageBuffer = new byte[PORT_CONFIG_TOTAL_MESSAGE_LENGTH];
        messageBuffer[0] = PORT_CONFIG_BYTE_0;
        messageBuffer[1] = PORT_CONFIG_BYTE_1;
        messageBuffer[2] = PORT_CONFIG_CLASS;
        messageBuffer[3] = PORT_CONFIG_ID;
        messageBuffer[4] = (byte)(PORT_CONFIG_MESSAGE_LENGTH & 0xff);
        messageBuffer[5] = (byte)((PORT_CONFIG_MESSAGE_LENGTH >> 8) & 0xff);
        messageBuffer[6] = 0;
        final Checksum checksum = Checksum.calculate(messageBuffer, 2, 5);
        messageBuffer[7] = (byte)checksum.getCkA();
        messageBuffer[8] = (byte)checksum.getCkB();

        writeBytesTo(messageBuffer, messageBuffer.length, DDC_WRITE_ADDRESS);

        // send configuration save
    }

    // Checksum is defined on page 135/136 of u-blox8 manual
}
