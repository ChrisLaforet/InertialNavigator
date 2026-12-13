package com.chrislaforetsoftware.control;

import com.chrislaforetsoftware.device.GyroAccelerometer;
import com.chrislaforetsoftware.device.I2CBuilder;
import com.chrislaforetsoftware.device.I2CSupport;
import com.chrislaforetsoftware.device.ImuSample;
import com.chrislaforetsoftware.math.Vector3;

/**
 * Controls both sensors of the LSM6DSL: the accelerometer and the gyroscope.
 */
public class AccelerometerController implements IController {

    // https://ozzmaker.com/wp-content/uploads/2020/08/lsm6dsl-datasheet.pdf

    /** The output data rate.  The code goes in the top four bits of CTRL1_XL and CTRL2_G (datasheet tables 52 and 55). */
    public enum DataRate {
        Data12_5Hz(0x1),
        Data26Hz(0x2),
        Data52Hz(0x3),
        Data104Hz(0x4),
        Data208Hz(0x5),
        Data416Hz(0x6),
        Data833Hz(0x7),
        Data1660Hz(0x8);

        private final int code;

        DataRate(int code) {
            this.code = code;
        }
    }

    /**
     * The accelerometer full scale.  The FS_XL codes are NOT in order of size (datasheet table 51):
     * 00 = 2 g, 01 = 16 g, 10 = 4 g, 11 = 8 g.  The sensitivity is in mg per count.
     */
    public enum AccelerometerRange {
        Range2G(0x0, 0.061),
        Range4G(0x2, 0.122),
        Range8G(0x3, 0.244),
        Range16G(0x1, 0.488);

        private final int code;
        private final double milliGPerCount;

        AccelerometerRange(int code, double milliGPerCount) {
            this.code = code;
            this.milliGPerCount = milliGPerCount;
        }
    }

    /**
     * The gyroscope full scale: FS_G codes 00, 01, 10, 11 for 250, 500, 1000 and 2000 dps, plus a separate FS_125 bit
     * for 125 dps (datasheet table 54).  The sensitivity is in millidegrees per second per count.
     */
    public enum GyroRange {
        Range125Dps(0x0, true, 4.375),
        Range250Dps(0x0, false, 8.75),
        Range500Dps(0x1, false, 17.5),
        Range1000Dps(0x2, false, 35.0),
        Range2000Dps(0x3, false, 70.0);

        private final int code;
        private final boolean fullScale125;
        private final double milliDegreesPerSecondPerCount;

        GyroRange(int code, boolean fullScale125, double milliDegreesPerSecondPerCount) {
            this.code = code;
            this.fullScale125 = fullScale125;
            this.milliDegreesPerSecondPerCount = milliDegreesPerSecondPerCount;
        }
    }

    public static final double STANDARD_GRAVITY_METERS_PER_SECOND_SQUARED = 9.80665;

    // CTRL3_C: BDU (bit 6) holds an output pair until both bytes are read; IF_INC (bit 2, on by default) steps the address
    private static final byte BLOCK_DATA_UPDATE_AND_ADDRESS_INCREMENT = 0x44;

    private static final int DATA_RATE_SHIFT = 4;
    private static final int FULL_SCALE_SHIFT = 2;
    private static final int GYRO_FULL_SCALE_125_BIT = 0x02;

    private static final int ACCELEROMETER_DATA_AVAILABLE = 0x01;       // STATUS_REG XLDA
    private static final int GYROSCOPE_DATA_AVAILABLE = 0x02;           // STATUS_REG GDA

    private static final int SAMPLE_BYTES = 12;         // gyro X Y Z (0x22 to 0x27) then accelerometer X Y Z (0x28 to 0x2D)
    private static final int AXIS_BYTES = 6;

    private GyroAccelerometer accelerometer;
    private AccelerometerRange accelerometerRange = AccelerometerRange.Range4G;
    private GyroRange gyroRange = GyroRange.Range500Dps;

    public AccelerometerController(GyroAccelerometer accelerometer) {
        this.accelerometer = accelerometer;
        accelerometer.writeByteTo(BLOCK_DATA_UPDATE_AND_ADDRESS_INCREMENT, GyroAccelerometer.LSM6DSL_CTRL3_C);
        enableAccelerometer(DataRate.Data104Hz, AccelerometerRange.Range4G);
        enableGyro(DataRate.Data104Hz, GyroRange.Range500Dps);
    }

    public I2CBuilder getI2CBuilder() {
        return accelerometer;
    }

    /** True when the WHO_AM_I register holds the value the LSM6DSL should report. */
    public boolean isPresent() {
        return (accelerometer.readByteFrom(GyroAccelerometer.LSM6DSL_WHO_AM_I) & 0xff) == GyroAccelerometer.LSM6DSL_WHO_AM_I_VALUE;
    }

    public void enableAccelerometer(DataRate dataRate, AccelerometerRange range) {
        accelerometer.writeByteTo(
            (byte)((dataRate.code << DATA_RATE_SHIFT) | (range.code << FULL_SCALE_SHIFT)),
            GyroAccelerometer.LSM6DSL_CTRL1_XL);
        accelerometerRange = range;
    }

    public void enableGyro(DataRate dataRate, GyroRange range) {
        int value = (dataRate.code << DATA_RATE_SHIFT) | (range.code << FULL_SCALE_SHIFT);
        if (range.fullScale125) {
            value |= GYRO_FULL_SCALE_125_BIT;
        }
        accelerometer.writeByteTo((byte)value, GyroAccelerometer.LSM6DSL_CTRL2_G);
        gyroRange = range;
    }

    public AccelerometerRange getAccelerometerRange() {
        return accelerometerRange;
    }

    public GyroRange getGyroRange() {
        return gyroRange;
    }

    /** True when both sensors have a new reading. */
    public boolean isSampleReady() {
        final int status = accelerometer.readByteFrom(GyroAccelerometer.LSM6DSL_STATUS_REG);
        return (status & (ACCELEROMETER_DATA_AVAILABLE | GYROSCOPE_DATA_AVAILABLE)) == (ACCELEROMETER_DATA_AVAILABLE | GYROSCOPE_DATA_AVAILABLE);
    }

    /** The raw counts for the accelerometer X, Y and Z axes. */
    public int[] readAccelerationRaw() {
        return toCounts(accelerometer.readBytesFrom(GyroAccelerometer.LSM6DSL_OUTX_L_XL, AXIS_BYTES), 0);
    }

    /** The raw counts for the gyroscope X, Y and Z axes. */
    public int[] readAngularRateRaw() {
        return toCounts(accelerometer.readBytesFrom(GyroAccelerometer.LSM6DSL_OUTX_L_G, AXIS_BYTES), 0);
    }

    /** The acceleration in g, including gravity. */
    public Vector3 readAccelerationG() {
        return toG(readAccelerationRaw());
    }

    /** The angular rate in degrees per second. */
    public Vector3 readAngularRateDegreesPerSecond() {
        return toDegreesPerSecond(readAngularRateRaw());
    }

    /**
     * Reads the gyroscope and accelerometer together, as the 12 consecutive registers they occupy.
     */
    public ImuSample readSample() {
        final byte[] bytes = accelerometer.readBytesFrom(GyroAccelerometer.LSM6DSL_OUTX_L_G, SAMPLE_BYTES);
        return new ImuSample(toG(toCounts(bytes, AXIS_BYTES)), toDegreesPerSecond(toCounts(bytes, 0)));
    }

    public Vector3 toG(int[] counts) {
        final double gPerCount = accelerometerRange.milliGPerCount / 1000.0;
        return new Vector3(counts[0] * gPerCount, counts[1] * gPerCount, counts[2] * gPerCount);
    }

    public Vector3 toDegreesPerSecond(int[] counts) {
        final double degreesPerCount = gyroRange.milliDegreesPerSecondPerCount / 1000.0;
        return new Vector3(counts[0] * degreesPerCount, counts[1] * degreesPerCount, counts[2] * degreesPerCount);
    }

    public static double getAccelerometerSensitivityMilliGPerCount(AccelerometerRange range) {
        return range.milliGPerCount;
    }

    public static double getGyroSensitivityMilliDegreesPerSecondPerCount(GyroRange range) {
        return range.milliDegreesPerSecondPerCount;
    }

    private static int[] toCounts(byte[] bytes, int offset) {
        return new int[] {
            I2CSupport.toSignedInt16(bytes[offset], bytes[offset + 1]),
            I2CSupport.toSignedInt16(bytes[offset + 2], bytes[offset + 3]),
            I2CSupport.toSignedInt16(bytes[offset + 4], bytes[offset + 5])
        };
    }
}
