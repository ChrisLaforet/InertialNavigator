package com.chrislaforetsoftware.control;

import com.chrislaforetsoftware.control.AccelerometerController.AccelerometerRange;
import com.chrislaforetsoftware.control.AccelerometerController.DataRate;
import com.chrislaforetsoftware.control.AccelerometerController.GyroRange;
import com.chrislaforetsoftware.device.FakeI2CBus;
import com.chrislaforetsoftware.device.GyroAccelerometer;
import com.chrislaforetsoftware.device.ImuSample;
import com.chrislaforetsoftware.math.Vector3;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class AccelerometerControllerTest {

    private static class TestGyroAccelerometer extends GyroAccelerometer {
        TestGyroAccelerometer(FakeI2CBus bus) {
            super(bus, 0x6a);
        }
    }

    private static AccelerometerController controllerOn(FakeI2CBus bus) {
        return new AccelerometerController(new TestGyroAccelerometer(bus));
    }

    private static void setCounts(FakeI2CBus bus, int register, int x, int y, int z) {
        final int[] values = {x, y, z};
        for (int axis = 0; axis < 3; axis++) {
            bus.setRegister(register + axis * 2, values[axis] & 0xff);
            bus.setRegister(register + axis * 2 + 1, (values[axis] >> 8) & 0xff);
        }
    }

    private static int register(FakeI2CBus bus, int register) {
        return bus.getRegister(register) & 0xff;
    }

    @Test
    void givenNewController_whenCreated_thenBothSensorsAreOnWithBlockDataUpdate() {
        final FakeI2CBus bus = new FakeI2CBus();

        controllerOn(bus);

        assertEquals(0x44, register(bus, GyroAccelerometer.LSM6DSL_CTRL3_C));          // BDU and address increment
        assertEquals(0x48, register(bus, GyroAccelerometer.LSM6DSL_CTRL1_XL));         // 104 Hz, +/-4 g
        assertEquals(0x44, register(bus, GyroAccelerometer.LSM6DSL_CTRL2_G));          // 104 Hz, 500 dps
    }

    @Test
    void givenEachAccelerometerRange_whenEnabling_thenTheOutOfOrderDatasheetCodesAreUsed() {
        final FakeI2CBus bus = new FakeI2CBus();
        final AccelerometerController controller = controllerOn(bus);

        controller.enableAccelerometer(DataRate.Data104Hz, AccelerometerRange.Range2G);
        assertEquals(0x40, register(bus, GyroAccelerometer.LSM6DSL_CTRL1_XL));
        controller.enableAccelerometer(DataRate.Data104Hz, AccelerometerRange.Range16G);
        assertEquals(0x44, register(bus, GyroAccelerometer.LSM6DSL_CTRL1_XL));        // 01 is 16 g, not 4 g
        controller.enableAccelerometer(DataRate.Data104Hz, AccelerometerRange.Range4G);
        assertEquals(0x48, register(bus, GyroAccelerometer.LSM6DSL_CTRL1_XL));
        controller.enableAccelerometer(DataRate.Data104Hz, AccelerometerRange.Range8G);
        assertEquals(0x4c, register(bus, GyroAccelerometer.LSM6DSL_CTRL1_XL));
        assertEquals(AccelerometerRange.Range8G, controller.getAccelerometerRange());
    }

    @Test
    void givenEachGyroRange_whenEnabling_thenFullScaleBitsMatchTheDatasheet() {
        final FakeI2CBus bus = new FakeI2CBus();
        final AccelerometerController controller = controllerOn(bus);

        controller.enableGyro(DataRate.Data104Hz, GyroRange.Range250Dps);
        assertEquals(0x40, register(bus, GyroAccelerometer.LSM6DSL_CTRL2_G));
        controller.enableGyro(DataRate.Data104Hz, GyroRange.Range500Dps);
        assertEquals(0x44, register(bus, GyroAccelerometer.LSM6DSL_CTRL2_G));
        controller.enableGyro(DataRate.Data104Hz, GyroRange.Range1000Dps);
        assertEquals(0x48, register(bus, GyroAccelerometer.LSM6DSL_CTRL2_G));
        controller.enableGyro(DataRate.Data104Hz, GyroRange.Range2000Dps);
        assertEquals(0x4c, register(bus, GyroAccelerometer.LSM6DSL_CTRL2_G));
        controller.enableGyro(DataRate.Data104Hz, GyroRange.Range125Dps);
        assertEquals(0x42, register(bus, GyroAccelerometer.LSM6DSL_CTRL2_G));          // FS_125 bit
        assertEquals(GyroRange.Range125Dps, controller.getGyroRange());
    }

    @Test
    void givenEachDataRate_whenEnabling_thenCodeIsInTheTopFourBits() {
        final FakeI2CBus bus = new FakeI2CBus();
        final AccelerometerController controller = controllerOn(bus);
        final DataRate[] rates = {DataRate.Data12_5Hz, DataRate.Data26Hz, DataRate.Data52Hz, DataRate.Data104Hz,
            DataRate.Data208Hz, DataRate.Data416Hz, DataRate.Data833Hz, DataRate.Data1660Hz};
        final int[] expected = {0x10, 0x20, 0x30, 0x40, 0x50, 0x60, 0x70, 0x80};

        for (int index = 0; index < rates.length; index++) {
            controller.enableAccelerometer(rates[index], AccelerometerRange.Range2G);
            controller.enableGyro(rates[index], GyroRange.Range250Dps);
            assertEquals(expected[index], register(bus, GyroAccelerometer.LSM6DSL_CTRL1_XL));
            assertEquals(expected[index], register(bus, GyroAccelerometer.LSM6DSL_CTRL2_G));
        }
    }

    @Test
    void givenWhoAmIRegister_whenChecking_thenPresentOnlyForTheLsm6dslValue() {
        final FakeI2CBus bus = new FakeI2CBus();
        final AccelerometerController controller = controllerOn(bus);

        assertFalse(controller.isPresent());
        bus.setRegister(GyroAccelerometer.LSM6DSL_WHO_AM_I, 0x6a);
        assertTrue(controller.isPresent());
        bus.setRegister(GyroAccelerometer.LSM6DSL_WHO_AM_I, 0x3d);
        assertFalse(controller.isPresent());
    }

    @Test
    void givenStatusRegister_whenCheckingSampleReady_thenBothSensorsMustHaveData() {
        final FakeI2CBus bus = new FakeI2CBus();
        final AccelerometerController controller = controllerOn(bus);

        bus.setRegister(GyroAccelerometer.LSM6DSL_STATUS_REG, 0x00);
        assertFalse(controller.isSampleReady());
        bus.setRegister(GyroAccelerometer.LSM6DSL_STATUS_REG, 0x01);        // accelerometer only
        assertFalse(controller.isSampleReady());
        bus.setRegister(GyroAccelerometer.LSM6DSL_STATUS_REG, 0x02);        // gyroscope only
        assertFalse(controller.isSampleReady());
        bus.setRegister(GyroAccelerometer.LSM6DSL_STATUS_REG, 0x04);        // temperature only
        assertFalse(controller.isSampleReady());
        bus.setRegister(GyroAccelerometer.LSM6DSL_STATUS_REG, 0x07);
        assertTrue(controller.isSampleReady());
    }

    @Test
    void givenOutputRegisters_whenReadingRawCounts_thenSignedLittleEndianPerAxis() {
        final FakeI2CBus bus = new FakeI2CBus();
        final AccelerometerController controller = controllerOn(bus);
        setCounts(bus, GyroAccelerometer.LSM6DSL_OUTX_L_XL, 0x1234, -2, -32768);
        setCounts(bus, GyroAccelerometer.LSM6DSL_OUTX_L_G, -1, 32767, 5);

        assertArrayEquals(new Object[] {0x1234, -2, -32768}, Arrays.stream(controller.readAccelerationRaw()).boxed().toArray());
        assertArrayEquals(new Object[] {-1, 32767, 5}, Arrays.stream(controller.readAngularRateRaw()).boxed().toArray());
    }

    @Test
    void givenCountsAtFourG_whenReadingAcceleration_thenScaledToG() {
        final FakeI2CBus bus = new FakeI2CBus();
        final AccelerometerController controller = controllerOn(bus);             // +/-4 g: 0.122 mg per count
        setCounts(bus, GyroAccelerometer.LSM6DSL_OUTX_L_XL, 8197, -4098, 0);

        final Vector3 acceleration = controller.readAccelerationG();

        assertEquals(1.0, acceleration.getX(), 1e-3);
        assertEquals(-0.5, acceleration.getY(), 1e-3);
        assertEquals(0.0, acceleration.getZ(), 1e-9);
    }

    @Test
    void givenCountsAtTwoG_whenReadingAcceleration_thenSensitivityFollowsTheRange() {
        final FakeI2CBus bus = new FakeI2CBus();
        final AccelerometerController controller = controllerOn(bus);
        controller.enableAccelerometer(DataRate.Data104Hz, AccelerometerRange.Range2G);        // 0.061 mg per count
        setCounts(bus, GyroAccelerometer.LSM6DSL_OUTX_L_XL, 16393, 0, 0);

        assertEquals(1.0, controller.readAccelerationG().getX(), 1e-3);
    }

    @Test
    void givenCountsAt500Dps_whenReadingAngularRate_thenScaledToDegreesPerSecond() {
        final FakeI2CBus bus = new FakeI2CBus();
        final AccelerometerController controller = controllerOn(bus);             // 500 dps: 17.5 mdps per count
        setCounts(bus, GyroAccelerometer.LSM6DSL_OUTX_L_G, 1000, -2000, 0);

        final Vector3 rate = controller.readAngularRateDegreesPerSecond();

        assertEquals(17.5, rate.getX(), 1e-9);
        assertEquals(-35.0, rate.getY(), 1e-9);
        assertEquals(0.0, rate.getZ(), 1e-9);
    }

    @Test
    void givenSample_whenReading_thenGyroAndAccelerometerComeFromTheirOwnRegisters() {
        final FakeI2CBus bus = new FakeI2CBus();
        final AccelerometerController controller = controllerOn(bus);
        setCounts(bus, GyroAccelerometer.LSM6DSL_OUTX_L_G, 100, 200, 300);
        setCounts(bus, GyroAccelerometer.LSM6DSL_OUTX_L_XL, 8197, 0, 0);
        bus.getReadRegisters().clear();

        final ImuSample sample = controller.readSample();

        assertEquals(1.0, sample.getAcceleration().getX(), 1e-3);
        assertEquals(1.75, sample.getAngularRate().getX(), 1e-9);
        assertEquals(3.5, sample.getAngularRate().getY(), 1e-9);
        assertEquals(5.25, sample.getAngularRate().getZ(), 1e-9);
        // the twelve registers 0x22 to 0x2d in order, low byte before high byte
        assertEquals(12, bus.getReadRegisters().size());
        assertEquals(0x22, bus.getReadRegisters().get(0).intValue());
        assertEquals(0x2d, bus.getReadRegisters().get(11).intValue());
    }

    @Test
    void givenEachRange_whenAskingSensitivity_thenMatchesTheDatasheet() {
        assertEquals(0.061, AccelerometerController.getAccelerometerSensitivityMilliGPerCount(AccelerometerRange.Range2G), 0.0);
        assertEquals(0.122, AccelerometerController.getAccelerometerSensitivityMilliGPerCount(AccelerometerRange.Range4G), 0.0);
        assertEquals(0.244, AccelerometerController.getAccelerometerSensitivityMilliGPerCount(AccelerometerRange.Range8G), 0.0);
        assertEquals(0.488, AccelerometerController.getAccelerometerSensitivityMilliGPerCount(AccelerometerRange.Range16G), 0.0);
        assertEquals(4.375, AccelerometerController.getGyroSensitivityMilliDegreesPerSecondPerCount(GyroRange.Range125Dps), 0.0);
        assertEquals(8.75, AccelerometerController.getGyroSensitivityMilliDegreesPerSecondPerCount(GyroRange.Range250Dps), 0.0);
        assertEquals(17.5, AccelerometerController.getGyroSensitivityMilliDegreesPerSecondPerCount(GyroRange.Range500Dps), 0.0);
        assertEquals(35.0, AccelerometerController.getGyroSensitivityMilliDegreesPerSecondPerCount(GyroRange.Range1000Dps), 0.0);
        assertEquals(70.0, AccelerometerController.getGyroSensitivityMilliDegreesPerSecondPerCount(GyroRange.Range2000Dps), 0.0);
    }
}
