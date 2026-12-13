package com.chrislaforetsoftware.control;

import com.chrislaforetsoftware.device.I2CBuilder;
import com.chrislaforetsoftware.device.I2CSupport;
import com.chrislaforetsoftware.device.Magnetometer;
import com.chrislaforetsoftware.math.Vector3;

import java.util.ArrayList;
import java.util.List;

public class MagnetometerController implements IController {

    public enum ScaleRange {
        Range4Gauss,
        Range8Gauss,
        Range12Gauss,
        Range16Gauss
    };

    public enum DataRate {
        Data5Hz,
        Data10Hz,
        Data20Hz,
        Data40Hz,
        Data80Hz
    };

    public enum Status {
        DataOverrun,
        ZDataOverrun,
        YDataOverrun,
        XDataOverrun,
        DataAvailable,
        ZDataAvailable,
        YDataAvailable,
        XDataAvailable
    }

    // LSB per gauss for each scale range (LIS3MDL datasheet, table 2)
    private static final double[] SENSITIVITY_LSB_PER_GAUSS = {6842.0, 3421.0, 2281.0, 1711.0};

    // The device powers up in power-down mode (CTRL_REG3 MD = 11); 00 is continuous conversion
    private static final byte CONTINUOUS_CONVERSION = 0x00;

    // CTRL_REG5 BDU: an output pair is not updated between reading its low and high byte
    private static final byte BLOCK_DATA_UPDATE = 0x40;

    // Z axis operating mode lives in CTRL_REG4 bits 3:2 (00 low, 01 medium, 10 high)
    private static final byte Z_LOW_POWER = 0x0;
    private static final byte Z_MEDIUM_POWER = 0x4;
    private static final byte Z_HIGH_POWER = 0x8;

    // A reading of this size or more means the sensor ran out of range, so the value cannot be trusted
    public static final int SATURATED_COUNT = 32767;

    //https://ozzmaker.com/wp-content/uploads/2020/08/lis3mdl.pdf
    private Magnetometer magnetometer;
    private ScaleRange scaleRange = ScaleRange.Range4Gauss;

    public MagnetometerController(Magnetometer magnetometer) {
        this.magnetometer = magnetometer;
        enableLowPowerAndSensitivity();
    }

    public I2CBuilder getI2CBuilder() {
        return magnetometer;
    }

    /** True when the WHO_AM_I register holds the value the LIS3MDL should report. */
    public boolean isPresent() {
        return (magnetometer.readByteFrom(Magnetometer.LIS3MDL_WHO_AM_I) & 0xff) == Magnetometer.LIS3MDL_WHO_AM_I_VALUE;
    }

    public void setScaleRangeTo(ScaleRange scaleRange) {
        magnetometer.writeByteTo((byte)(scaleRange.ordinal() << 5), Magnetometer.LIS3MDL_CTRL_REG2);
        this.scaleRange = scaleRange;
    }

    public ScaleRange getScaleRange() {
        return scaleRange;
    }

    public void enableLowPowerAndSensitivity() {
        magnetometer.writeByteTo((byte)0x80, Magnetometer.LIS3MDL_CTRL_REG1);
        magnetometer.writeByteTo(Z_LOW_POWER, Magnetometer.LIS3MDL_CTRL_REG4);

        setDataRate(DataRate.Data5Hz);
        startMeasuring();
    }

    public void enableMediumPowerAndSensitivity() {
        magnetometer.writeByteTo((byte)0xB4, Magnetometer.LIS3MDL_CTRL_REG1);
        magnetometer.writeByteTo(Z_MEDIUM_POWER, Magnetometer.LIS3MDL_CTRL_REG4);

        setDataRate(DataRate.Data20Hz);
        startMeasuring();
    }

    public void enableHighPowerAndSensitivity() {
        magnetometer.writeByteTo((byte)0xDC, Magnetometer.LIS3MDL_CTRL_REG1);
        magnetometer.writeByteTo(Z_HIGH_POWER, Magnetometer.LIS3MDL_CTRL_REG4);

        setDataRate(DataRate.Data80Hz);
        startMeasuring();
    }

    private void startMeasuring() {
        magnetometer.writeByteTo(CONTINUOUS_CONVERSION, Magnetometer.LIS3MDL_CTRL_REG3);
        magnetometer.writeByteTo(BLOCK_DATA_UPDATE, Magnetometer.LIS3MDL_CTRL_REG5);
    }

    public void setDataRate(DataRate dataRate) {
        byte value = (byte)(magnetometer.readByteFrom(Magnetometer.LIS3MDL_CTRL_REG1) & 0xe3);
        switch (dataRate) {
            case Data5Hz:
                value |= 0xc;
                break;
            case Data10Hz:
                value |= 0X10;
                break;
            case Data20Hz:
                value |= 0x14;
                break;
            case Data40Hz:
                value |= 0x18;
                break;
            case Data80Hz:
                value |= 0x1c;
                break;
        }
        magnetometer.writeByteTo(value, Magnetometer.LIS3MDL_CTRL_REG1);
    }

    public List<Status> getStatus() {
        final List<Status> statuses = new ArrayList<>();
        byte status = magnetometer.readByteFrom(Magnetometer.LIS3MDL_STATUS_REG);
        // each bit is its own flag, so every one is checked
        if ((status & 0x1) != 0) {
            statuses.add(Status.XDataAvailable);
        }
        if ((status & 0x2) != 0) {
            statuses.add(Status.YDataAvailable);
        }
        if ((status & 0x4) != 0) {
            statuses.add(Status.ZDataAvailable);
        }
        if ((status & 0x8) != 0) {
            statuses.add(Status.DataAvailable);
        }
        if ((status & 0x10) != 0) {
            statuses.add(Status.XDataOverrun);
        }
        if ((status & 0x20) != 0) {
            statuses.add(Status.YDataOverrun);
        }
        if ((status & 0x40) != 0) {
            statuses.add(Status.ZDataOverrun);
        }
        if ((status & 0x80) != 0) {
            statuses.add(Status.DataOverrun);
        }
        return statuses;
    }

    /** True when a new reading is ready on all three axes (ZYXDA). */
    public boolean isDataReady() {
        return (magnetometer.readByteFrom(Magnetometer.LIS3MDL_STATUS_REG) & 0x8) != 0;
    }

    /** The raw output counts for X, Y and Z (signed 16 bit, low byte first). */
    public int[] readRawCounts() {
        return new int[] {
            magnetometer.readSignedInt16From(Magnetometer.LIS3MDL_OUT_X_L),
            magnetometer.readSignedInt16From(Magnetometer.LIS3MDL_OUT_Y_L),
            magnetometer.readSignedInt16From(Magnetometer.LIS3MDL_OUT_Z_L)
        };
    }

    /** True if any axis ran out of range at the current scale. */
    public static boolean isSaturated(int[] counts) {
        for (int count : counts) {
            if (count >= SATURATED_COUNT || count <= -SATURATED_COUNT - 1) {
                return true;
            }
        }
        return false;
    }

    public static double getSensitivityLsbPerGauss(ScaleRange scaleRange) {
        return SENSITIVITY_LSB_PER_GAUSS[scaleRange.ordinal()];
    }

    /** Converts raw counts to gauss at the current scale range. */
    public Vector3 toGauss(int[] counts) {
        final double sensitivity = getSensitivityLsbPerGauss(scaleRange);
        return new Vector3(counts[0] / sensitivity, counts[1] / sensitivity, counts[2] / sensitivity);
    }

    /** Reads the magnetic field in gauss (the sensor frame, not yet corrected for hard or soft iron). */
    public Vector3 readFieldGauss() {
        return toGauss(readRawCounts());
    }

    /**
     * The raw temperature count.  The datasheet gives only the change with temperature (8 counts per degree C),
     * not an absolute zero, so this is for watching drift rather than for a thermometer reading.
     */
    public int getTemperature() {
        byte tempLow = magnetometer.readByteFrom(Magnetometer.LIS3MDL_TEMP_OUT_L);
        byte tempHigh = magnetometer.readByteFrom(Magnetometer.LIS3MDL_TEMP_OUT_H);
        return I2CSupport.toSignedInt16(tempLow, tempHigh);
    }
}
