package com.chrislaforetsoftware.device;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class I2CBuilderTest {

    private static class TestDevice extends I2CBuilder {
        TestDevice(I2CBus bus) {
            super(bus, 0x42);
        }

        @Override
        public String getDeviceName() {
            return "TestDevice";
        }
    }

    @Test
    void givenRegisterValue_whenReadingByte_thenReturnsValue() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(0x0f, 0x6a);

        assertEquals(0x6a, new TestDevice(bus).readByteFrom(0x0f));
    }

    @Test
    void givenValue_whenWritingByte_thenRegisterHoldsValue() {
        final FakeI2CBus bus = new FakeI2CBus();

        new TestDevice(bus).writeByteTo((byte)0x80, 0x20);

        assertEquals((byte)0x80, bus.getRegister(0x20));
    }

    @Test
    void givenValues_whenWritingBytes_thenEachByteIsWrittenToTheSameRegister() {
        final FakeI2CBus bus = new FakeI2CBus();

        new TestDevice(bus).writeBytesTo(new byte[] {1, 2, 3}, 3, 0xff);

        assertEquals(3, bus.getWrittenRegisters().size());
        assertEquals(0xff, bus.getWrittenRegisters().get(2).intValue());
        assertEquals((byte)3, bus.getRegister(0xff));
    }

    @Test
    void givenConsecutiveRegisters_whenReadingBytes_thenReturnsThemInOrder() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(0x28, 0x01);
        bus.setRegister(0x29, 0x02);
        bus.setRegister(0x2a, 0x03);

        final byte[] values = new TestDevice(bus).readBytesFrom(0x28, 3);

        assertArrayEquals(new byte[] {1, 2, 3}, values);
    }

    @Test
    void givenHighByteAbove0x7f_whenReadingUnsignedInt16_thenNotNegative() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(0x10, 0x34);
        bus.setRegister(0x11, 0x92);

        assertEquals(0x9234, new TestDevice(bus).readUnsignedInt16From(0x10));
    }

    @Test
    void givenNegativeValue_whenReadingSignedInt16_thenNegative() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(0x10, 0xfe);
        bus.setRegister(0x11, 0xff);

        assertEquals(-2, new TestDevice(bus).readSignedInt16From(0x10));
    }

    @Test
    void givenPositiveValue_whenReadingSignedInt16_thenPositive() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(0x10, 0xff);
        bus.setRegister(0x11, 0x7f);

        assertEquals(32767, new TestDevice(bus).readSignedInt16From(0x10));
    }

    @Test
    void givenFourRegisters_whenReadingUnsignedInt32_thenUsesConsecutiveRegisters() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(0x10, 0x78);
        bus.setRegister(0x11, 0x56);
        bus.setRegister(0x12, 0x34);
        bus.setRegister(0x13, 0x12);

        assertEquals(0x12345678L, new TestDevice(bus).readUnsignedInt32From(0x10));
        assertEquals(4, bus.getReadRegisters().size());
        assertEquals(0x12, bus.getReadRegisters().get(2).intValue());
    }

    @Test
    void givenNegativeValue_whenReadingSignedInt32_thenNegative() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(0x10, 0xff);
        bus.setRegister(0x11, 0xff);
        bus.setRegister(0x12, 0xff);
        bus.setRegister(0x13, 0xff);

        assertEquals(-1L, new TestDevice(bus).readSignedInt32From(0x10));
    }

    @Test
    void givenSimulatedBus_whenGettingDetails_thenIncludesNameAndAddress() {
        final String details = new TestDevice(new FakeI2CBus()).getDetails();

        assertTrue(details.contains("TestDevice"));
        assertTrue(details.contains("0x42"));
    }
}
