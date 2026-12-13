package com.chrislaforetsoftware.control;

import com.chrislaforetsoftware.device.FakeI2CBus;
import com.chrislaforetsoftware.device.Magnetometer;
import com.chrislaforetsoftware.math.Vector3;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MagnetometerControllerTest {

    private static class TestMagnetometer extends Magnetometer {
        TestMagnetometer(FakeI2CBus bus) {
            super(bus, 0x1c);
        }
    }

    private static MagnetometerController controllerOn(FakeI2CBus bus) {
        return new MagnetometerController(new TestMagnetometer(bus));
    }

    private static void setCounts(FakeI2CBus bus, int register, int low, int high) {
        bus.setRegister(register, low);
        bus.setRegister(register + 1, high);
    }

    @Test
    void givenNewController_whenCreated_thenMeasurementIsStartedInContinuousMode() {
        final FakeI2CBus bus = new FakeI2CBus();
        bus.setRegister(Magnetometer.LIS3MDL_CTRL_REG3, 0x03);      // the power-up value: power-down

        controllerOn(bus);

        assertEquals(0x00, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG3) & 0x03);
        assertEquals(0x40, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG5) & 0xff);      // block data update
        assertEquals(0x8c, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG1) & 0xff);      // temperature on, low power, 5 Hz
        assertEquals(0x00, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG4) & 0xff);
    }

    @Test
    void givenMediumPower_whenEnabling_thenXYAndZModesAreMediumAt20Hz() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);

        controller.enableMediumPowerAndSensitivity();

        assertEquals(0xb4, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG1) & 0xff);
        assertEquals(0x04, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG4) & 0xff);
        assertEquals(0x00, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG3) & 0x03);
    }

    @Test
    void givenHighPower_whenEnabling_thenZModeIsHighToMatchXY() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);

        controller.enableHighPowerAndSensitivity();

        assertEquals(0xdc, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG1) & 0xff);
        assertEquals(0x08, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG4) & 0xff);
        assertEquals(0x00, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG3) & 0x03);
    }

    @Test
    void givenDataRate_whenSetting_thenOnlyTheRateBitsChange() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);
        bus.setRegister(Magnetometer.LIS3MDL_CTRL_REG1, 0xc0);

        controller.setDataRate(MagnetometerController.DataRate.Data10Hz);
        assertEquals(0xd0, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG1) & 0xff);

        controller.setDataRate(MagnetometerController.DataRate.Data40Hz);
        assertEquals(0xd8, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG1) & 0xff);
    }

    @Test
    void givenScaleRange_whenSetting_thenRegisterAndRangeAreUpdated() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);
        assertEquals(MagnetometerController.ScaleRange.Range4Gauss, controller.getScaleRange());

        controller.setScaleRangeTo(MagnetometerController.ScaleRange.Range8Gauss);
        assertEquals(0x20, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG2) & 0xff);
        controller.setScaleRangeTo(MagnetometerController.ScaleRange.Range12Gauss);
        assertEquals(0x40, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG2) & 0xff);
        controller.setScaleRangeTo(MagnetometerController.ScaleRange.Range16Gauss);
        assertEquals(0x60, bus.getRegister(Magnetometer.LIS3MDL_CTRL_REG2) & 0xff);
        assertEquals(MagnetometerController.ScaleRange.Range16Gauss, controller.getScaleRange());
    }

    @Test
    void givenWhoAmIRegister_whenChecking_thenPresentOnlyForTheLis3mdlValue() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);

        assertFalse(controller.isPresent());
        bus.setRegister(Magnetometer.LIS3MDL_WHO_AM_I, 0x3d);
        assertTrue(controller.isPresent());
        bus.setRegister(Magnetometer.LIS3MDL_WHO_AM_I, 0x6a);
        assertFalse(controller.isPresent());
    }

    @Test
    void givenSeveralStatusBitsSet_whenGettingStatus_thenAllAreReported() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);
        bus.setRegister(Magnetometer.LIS3MDL_STATUS_REG, 0x0f);

        final List<MagnetometerController.Status> statuses = controller.getStatus();

        assertEquals(Arrays.asList(
            MagnetometerController.Status.XDataAvailable,
            MagnetometerController.Status.YDataAvailable,
            MagnetometerController.Status.ZDataAvailable,
            MagnetometerController.Status.DataAvailable), statuses);
    }

    @Test
    void givenOverrunBitsSet_whenGettingStatus_thenAllAreReported() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);
        bus.setRegister(Magnetometer.LIS3MDL_STATUS_REG, 0xf0);

        assertEquals(Arrays.asList(
            MagnetometerController.Status.XDataOverrun,
            MagnetometerController.Status.YDataOverrun,
            MagnetometerController.Status.ZDataOverrun,
            MagnetometerController.Status.DataOverrun), controller.getStatus());
    }

    @Test
    void givenDataAvailableAndOverrun_whenGettingStatus_thenBothAreReported() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);
        bus.setRegister(Magnetometer.LIS3MDL_STATUS_REG, 0x88);

        assertEquals(Arrays.asList(
            MagnetometerController.Status.DataAvailable,
            MagnetometerController.Status.DataOverrun), controller.getStatus());
    }

    @Test
    void givenStatusOfZero_whenGettingStatus_thenNoFlags() {
        assertTrue(controllerOn(new FakeI2CBus()).getStatus().isEmpty());
    }

    @Test
    void givenStatusRegister_whenCheckingDataReady_thenOnlyTheAllAxesBitCounts() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);

        bus.setRegister(Magnetometer.LIS3MDL_STATUS_REG, 0x07);        // single axes only
        assertFalse(controller.isDataReady());
        bus.setRegister(Magnetometer.LIS3MDL_STATUS_REG, 0x08);
        assertTrue(controller.isDataReady());
    }

    @Test
    void givenOutputRegisters_whenReadingRawCounts_thenSignedLittleEndianPerAxis() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);
        setCounts(bus, Magnetometer.LIS3MDL_OUT_X_L, 0x34, 0x12);
        setCounts(bus, Magnetometer.LIS3MDL_OUT_Y_L, 0xfe, 0xff);
        setCounts(bus, Magnetometer.LIS3MDL_OUT_Z_L, 0x00, 0x80);

        final int[] counts = controller.readRawCounts();

        assertEquals(0x1234, counts[0]);
        assertEquals(-2, counts[1]);
        assertEquals(-32768, counts[2]);
    }

    @Test
    void givenAxis_whenReadingRawCounts_thenLowByteIsReadBeforeHighByte() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);
        bus.getReadRegisters().clear();

        controller.readRawCounts();

        // with block data update on, an output pair is held from the low byte read until the high byte is read
        assertEquals(Arrays.asList(0x28, 0x29, 0x2a, 0x2b, 0x2c, 0x2d), bus.getReadRegisters());
    }

    @Test
    void givenFourGaussRange_whenReadingField_thenCountsAreScaledBySensitivity() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);
        setCounts(bus, Magnetometer.LIS3MDL_OUT_X_L, 6842 & 0xff, 6842 >> 8);
        setCounts(bus, Magnetometer.LIS3MDL_OUT_Y_L, (-3421) & 0xff, ((-3421) >> 8) & 0xff);
        setCounts(bus, Magnetometer.LIS3MDL_OUT_Z_L, 0, 0);

        final Vector3 field = controller.readFieldGauss();

        assertEquals(1.0, field.getX(), 1e-9);
        assertEquals(-0.5, field.getY(), 1e-9);
        assertEquals(0.0, field.getZ(), 1e-9);
    }

    @Test
    void givenEightGaussRange_whenReadingField_thenSensitivityHalves() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);
        controller.setScaleRangeTo(MagnetometerController.ScaleRange.Range8Gauss);
        setCounts(bus, Magnetometer.LIS3MDL_OUT_X_L, 3421 & 0xff, 3421 >> 8);

        assertEquals(1.0, controller.readFieldGauss().getX(), 1e-9);
    }

    @Test
    void givenEachRange_whenAskingSensitivity_thenMatchesTheDatasheet() {
        assertEquals(6842.0, MagnetometerController.getSensitivityLsbPerGauss(MagnetometerController.ScaleRange.Range4Gauss), 0.0);
        assertEquals(3421.0, MagnetometerController.getSensitivityLsbPerGauss(MagnetometerController.ScaleRange.Range8Gauss), 0.0);
        assertEquals(2281.0, MagnetometerController.getSensitivityLsbPerGauss(MagnetometerController.ScaleRange.Range12Gauss), 0.0);
        assertEquals(1711.0, MagnetometerController.getSensitivityLsbPerGauss(MagnetometerController.ScaleRange.Range16Gauss), 0.0);
    }

    @Test
    void givenCounts_whenCheckingSaturation_thenOnlyTheEndsOfTheRangeCount() {
        assertTrue(MagnetometerController.isSaturated(new int[] {32767, 0, 0}));
        assertTrue(MagnetometerController.isSaturated(new int[] {0, -32768, 0}));
        assertTrue(MagnetometerController.isSaturated(new int[] {0, 0, 32767}));
        assertFalse(MagnetometerController.isSaturated(new int[] {32766, -32767, 5}));
    }

    @Test
    void givenTemperatureRegisters_whenReading_thenSignedCount() {
        final FakeI2CBus bus = new FakeI2CBus();
        final MagnetometerController controller = controllerOn(bus);

        setCounts(bus, Magnetometer.LIS3MDL_TEMP_OUT_L, 0xf8, 0xff);
        assertEquals(-8, controller.getTemperature());
        setCounts(bus, Magnetometer.LIS3MDL_TEMP_OUT_L, 0x10, 0x01);
        assertEquals(272, controller.getTemperature());
    }
}
