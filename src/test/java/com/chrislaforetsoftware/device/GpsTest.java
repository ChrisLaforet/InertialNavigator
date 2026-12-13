package com.chrislaforetsoftware.device;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GpsTest {

    private static class TestGps extends Gps {
        TestGps(I2CBus bus) {
            super(bus, 0x42);
        }
    }

    @Test
    void givenCountRegisters_whenReadingBytesAvailable_thenHighByteIsAtFd() {
        // captured from the receiver: 0x01 0x22 means 290 bytes waiting
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(Gps.DDC_NUMBER_BYTES_AVAILABLE_MSB, 0x01);
        bus.setRegister(Gps.DDC_NUMBER_BYTES_AVAILABLE_LSB, 0x22);

        assertEquals(290, new TestGps(bus).readBytesAvailable());
    }

    @Test
    void givenCountOfZero_whenReadingBytesAvailable_thenZero() {
        assertEquals(0, new TestGps(new FakeI2CBus()).readBytesAvailable());
    }

    @Test
    void givenLowByteAbove0x7f_whenReadingBytesAvailable_thenNotNegative() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(Gps.DDC_NUMBER_BYTES_AVAILABLE_MSB, 0x00);
        bus.setRegister(Gps.DDC_NUMBER_BYTES_AVAILABLE_LSB, 0xf0);

        assertEquals(240, new TestGps(bus).readBytesAvailable());
    }

    @Test
    void givenCount_whenReadingStream_thenReadsTheStreamRegisterThatManyTimes() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(Gps.DDC_DATASTREAM, '$');

        final byte[] values = new TestGps(bus).readStream(4);

        assertEquals(4, values.length);
        assertEquals((byte)'$', values[3]);
        assertEquals(4, bus.getReadRegisters().size());
        assertEquals(Gps.DDC_DATASTREAM, bus.getReadRegisters().get(3).intValue());
    }

    @Test
    void givenBusFailsPartWayThroughAStreamRead_whenReadingStream_thenReturnsTheBytesAlreadyRead() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(Gps.DDC_DATASTREAM, '$');
        bus.failReadsAfter(3);

        final byte[] values = new TestGps(bus).readStream(10);

        assertEquals(3, values.length);
        assertEquals((byte)'$', values[2]);
    }

    @Test
    void givenBusFailsOnTheFirstByte_whenReadingStream_thenTheFailureIsReported() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.failReadsAfter(0);

        assertThrows(RuntimeException.class, () -> new TestGps(bus).readStream(10));
    }
}
