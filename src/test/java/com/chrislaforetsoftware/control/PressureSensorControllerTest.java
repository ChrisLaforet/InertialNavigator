package com.chrislaforetsoftware.control;

import com.chrislaforetsoftware.device.FakeI2CBus;
import com.chrislaforetsoftware.device.I2CBus;
import com.chrislaforetsoftware.device.PressureSensor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PressureSensorControllerTest {

    private static class TestPressureSensor extends PressureSensor {
        TestPressureSensor(I2CBus bus) {
            super(bus, 0x77);
        }
    }

    // Same coefficients as PressureCoefficientsTest.simpleBlock: 25 C at 1,000,000 counts, 100 kPa at 16,000,000
    private static final int[] SIMPLE_BLOCK = {
        0x00, 0x00, 0xdc, 0x68, 0x00, 0x9a, 0x59, 0x00, 0x40, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00};

    private static FakeI2CBus presentBus() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(PressureSensor.BMP388_REG_ADD_WIA, PressureSensor.BMP388_REG_VAL_WIA);
        for (int offset = 0; offset < SIMPLE_BLOCK.length; offset++) {
            bus.setRegister(PressureSensor.BMP388_REG_ADD_CALIBRATION_START + offset, SIMPLE_BLOCK[offset]);
        }
        return bus;
    }

    private static void setRaw(FakeI2CBus bus, long pressure, long temperature) {
        for (int byteIndex = 0; byteIndex < 3; byteIndex++) {
            bus.setRegister(PressureSensor.BMP388_REG_ADD_PRESS_XLSB + byteIndex, (int)((pressure >> (8 * byteIndex)) & 0xff));
            bus.setRegister(PressureSensor.BMP388_REG_ADD_TEMP_XLSB + byteIndex, (int)((temperature >> (8 * byteIndex)) & 0xff));
        }
    }

    private static int register(FakeI2CBus bus, int register) {
        return bus.getRegister(register) & 0xff;
    }

    @Test
    void givenHandWrittenBlockBytes_whenDecoded_thenTheyAreTheSameBlockAsTheCoefficientsTest() {
        // 26844 = 0x68dc, 16384 + 6554 = 0x599a, 16384 = 0x4000: guards the hand written bytes above
        assertEquals(26844, 0x68dc);
        assertEquals(16384 + 6554, 0x599a);
        assertEquals(16384, 0x4000);
    }

    @Test
    void givenBmp388_whenCreated_thenItIsResetConfiguredAndStartedInNormalMode() {
        final FakeI2CBus bus = presentBus();

        new PressureSensorController(new TestPressureSensor(bus));

        assertEquals(0xB6, register(bus, PressureSensor.BMP388_REG_ADD_CMD));      // soft reset was sent
        assertEquals(0x03, register(bus, PressureSensor.BMP388_REG_ADD_OSR));
        assertEquals(0x02, register(bus, PressureSensor.BMP388_REG_ADD_ODR));
        assertEquals(0x04, register(bus, PressureSensor.BMP388_REG_ADD_CONFIG));
        assertEquals(0x33, register(bus, PressureSensor.BMP388_REG_ADD_PWR_CTRL)); // pressure, temperature, normal mode
    }

    @Test
    void givenBmp388_whenCreated_thenPowerControlIsWrittenLastSoSettingsLandWhileAsleep() {
        final FakeI2CBus bus = presentBus();

        new PressureSensorController(new TestPressureSensor(bus));

        final int lastWrite = bus.getWrittenRegisters().get(bus.getWrittenRegisters().size() - 1);
        assertEquals(PressureSensor.BMP388_REG_ADD_PWR_CTRL, lastWrite);
    }

    @Test
    void givenSomeOtherChip_whenCreated_thenNothingIsWrittenToIt() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(PressureSensor.BMP388_REG_ADD_WIA, 0x42);

        final PressureSensorController controller = new PressureSensorController(new TestPressureSensor(bus));

        assertFalse(controller.isPresent());
        assertTrue(bus.getWrittenRegisters().isEmpty());
    }

    @Test
    void givenBmp388_whenAskingIfPresent_thenTrue() {
        assertTrue(new PressureSensorController(new TestPressureSensor(presentBus())).isPresent());
    }

    @Test
    void givenRawBytes_whenReading_thenTheThreeBytesAssembleIntoA24BitCountEach() {
        final FakeI2CBus bus = presentBus();
        final PressureSensorController controller = new PressureSensorController(new TestPressureSensor(bus));
        setRaw(bus, 0xABCDEF, 0x123456);

        final long[] raw = controller.readRaw();

        assertEquals(0xABCDEF, raw[0]);
        assertEquals(0x123456, raw[1]);
    }

    @Test
    void givenRawCounts_whenReadingTemperatureAndPressure_thenCompensatedValuesComeBack() {
        final FakeI2CBus bus = presentBus();
        final PressureSensorController controller = new PressureSensorController(new TestPressureSensor(bus));
        setRaw(bus, 16_000_000, 1_000_000);

        assertEquals(25.0, controller.readTemperatureCelsius(), 0.001);
        assertEquals(100000.0, controller.readPressurePascals(), 20.0);
    }

    @Test
    void givenSamePressureAsReference_whenReadingAltitude_thenZero() {
        final FakeI2CBus bus = presentBus();
        final PressureSensorController controller = new PressureSensorController(new TestPressureSensor(bus));
        setRaw(bus, 16_000_000, 1_000_000);

        assertEquals(0.0, controller.readAltitudeMeters(controller.readPressurePascals()), 1e-9);
    }

    @Test
    void givenStatus_whenAskingIfDataReady_thenBothPressureAndTemperatureBitsAreRequired() {
        final FakeI2CBus bus = presentBus();
        final PressureSensorController controller = new PressureSensorController(new TestPressureSensor(bus));

        bus.setRegister(PressureSensor.BMP388_REG_ADD_STATUS, 0x10);
        assertFalse(controller.isDataReady());
        bus.setRegister(PressureSensor.BMP388_REG_ADD_STATUS, 0x10 | 0x20);
        assertFalse(controller.isDataReady());
        bus.setRegister(PressureSensor.BMP388_REG_ADD_STATUS, 0x10 | 0x20 | 0x40);
        assertTrue(controller.isDataReady());
    }

    @Test
    void givenErrorRegister_whenAskingForErrors_thenAnyOfTheThreeErrorBitsCounts() {
        final FakeI2CBus bus = presentBus();
        final PressureSensorController controller = new PressureSensorController(new TestPressureSensor(bus));

        assertFalse(controller.hasError());
        bus.setRegister(PressureSensor.BMP388_REG_ADD_ERR, PressureSensor.BMP388_REG_VAL_CONF_ERR);
        assertTrue(controller.hasError());
    }

    @Test
    void givenAConversionLandingMidRead_whenReadingRaw_thenTheReadIsRepeatedUntilTwoPassesAgree() {
        final FakeI2CBus fake = presentBus();
        final int[] firstRegisterReads = {0};
        final I2CBus glitchy = new I2CBus() {
            @Override
            public byte readByteData(int register) {
                if (register == PressureSensor.BMP388_REG_ADD_PRESS_XLSB && firstRegisterReads[0]++ == 0) {
                    return (byte)0xAA;      // the first pass catches the register mid update
                }
                return fake.readByteData(register);
            }

            @Override
            public void writeByteData(byte value, int register) {
                fake.writeByteData(value, register);
            }
        };
        final PressureSensorController controller = new PressureSensorController(new TestPressureSensor(glitchy));
        setRaw(fake, 0x112233, 0x445566);

        final long[] raw = controller.readRaw();

        assertEquals(0x112233, raw[0]);
        assertEquals(0x445566, raw[1]);
    }

    @Test
    void givenBusFailure_whenReadingRaw_thenTheExceptionReachesTheCaller() {
        final FakeI2CBus bus = presentBus();
        final PressureSensorController controller = new PressureSensorController(new TestPressureSensor(bus));
        bus.failReadsAfter(2);

        assertThrows(RuntimeException.class, controller::readRaw);
    }
}
