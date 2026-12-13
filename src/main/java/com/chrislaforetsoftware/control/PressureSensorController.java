package com.chrislaforetsoftware.control;

import com.chrislaforetsoftware.device.I2CBuilder;
import com.chrislaforetsoftware.device.PressureCoefficients;
import com.chrislaforetsoftware.device.PressureSensor;
import com.chrislaforetsoftware.math.Barometry;

public class PressureSensorController implements IController {

    // Pressure oversampling x8 (bits 2:0 = 3), temperature x1 (bits 5:3 = 0)
    private static final byte OVERSAMPLING = 0x03;

    // 50 Hz output
    private static final byte OUTPUT_RATE_50_HZ = 0x02;

    // IIR filter coefficient 3 lives in bits 3:1
    private static final byte IIR_COEFFICIENT_3 = 0x04;

    // Pressure and temperature on, normal (continuous) mode
    private static final byte PRESSURE_TEMPERATURE_NORMAL_MODE = (byte)(PressureSensor.BMP388_REG_VAL_PRESS_EN
            | PressureSensor.BMP388_REG_VAL_TEMP_EN | PressureSensor.BMP388_REG_VAL_NORMAL_MODE);

    private static final int RESET_SETTLE_MILLISECONDS = 10;
    private static final int RAW_READ_ATTEMPTS = 3;

    private PressureSensor pressureSensor;
    private PressureCoefficients coefficients;

    public PressureSensorController(PressureSensor pressureSensor) {
        this.pressureSensor = pressureSensor;
        if (isPresent()) {
            startMeasuring();
        }
    }

    @Override
    public I2CBuilder getI2CBuilder() {
        return pressureSensor;
    }

    /** True when the chip ID register holds the value of a BMP388. */
    public boolean isPresent() {
        return (pressureSensor.readByteFrom(PressureSensor.BMP388_REG_ADD_WIA) & 0xff) == PressureSensor.BMP388_REG_VAL_WIA;
    }

    /**
     * Resets the chip, reads its factory calibration and starts continuous measuring of pressure and temperature.
     */
    private void startMeasuring() {
        pressureSensor.writeByteTo((byte)PressureSensor.BMP388_REG_VAL_SOFT_RESET, PressureSensor.BMP388_REG_ADD_CMD);
        pressureSensor.sleepFor(RESET_SETTLE_MILLISECONDS);

        coefficients = new PressureCoefficients(pressureSensor.readBytesFrom(
                PressureSensor.BMP388_REG_ADD_CALIBRATION_START, PressureSensor.BMP388_CALIBRATION_LENGTH));

        // settings first while the chip is asleep after the reset, then the power control register starts it
        pressureSensor.writeByteTo(OVERSAMPLING, PressureSensor.BMP388_REG_ADD_OSR);
        pressureSensor.writeByteTo(OUTPUT_RATE_50_HZ, PressureSensor.BMP388_REG_ADD_ODR);
        pressureSensor.writeByteTo(IIR_COEFFICIENT_3, PressureSensor.BMP388_REG_ADD_CONFIG);
        pressureSensor.writeByteTo(PRESSURE_TEMPERATURE_NORMAL_MODE, PressureSensor.BMP388_REG_ADD_PWR_CTRL);
    }

    /** True when the chip reports a fatal, command or configuration error. */
    public boolean hasError() {
        return (pressureSensor.readByteFrom(PressureSensor.BMP388_REG_ADD_ERR) & 0x07) != 0;
    }

    /** True when both a new pressure and a new temperature reading are waiting. */
    public boolean isDataReady() {
        final int status = pressureSensor.readByteFrom(PressureSensor.BMP388_REG_ADD_STATUS) & 0xff;
        final int both = PressureSensor.BMP388_REG_VAL_DRDY_PRESS | PressureSensor.BMP388_REG_VAL_DRDY_TEMP;
        return (status & both) == both;
    }

    /**
     * Reads the 24 bit pressure and temperature counts.  The six bytes are read one register at a time, so a new
     * conversion landing in between would mix two readings; the read is repeated until two passes agree.
     * @return {raw pressure, raw temperature}
     */
    public long[] readRaw() {
        byte[] bytes = pressureSensor.readBytesFrom(PressureSensor.BMP388_REG_ADD_PRESS_XLSB, 6);
        for (int attempt = 1; attempt < RAW_READ_ATTEMPTS; attempt++) {
            final byte[] again = pressureSensor.readBytesFrom(PressureSensor.BMP388_REG_ADD_PRESS_XLSB, 6);
            if (java.util.Arrays.equals(bytes, again)) {
                break;
            }
            bytes = again;
        }
        return new long[] {toUnsigned24(bytes[0], bytes[1], bytes[2]), toUnsigned24(bytes[3], bytes[4], bytes[5])};
    }

    static long toUnsigned24(byte xlsb, byte lsb, byte msb) {
        return ((msb & 0xffL) << 16) | ((lsb & 0xffL) << 8) | (xlsb & 0xffL);
    }

    public double readTemperatureCelsius() {
        return coefficients.compensateTemperature(readRaw()[1]);
    }

    public double readPressurePascals() {
        final long[] raw = readRaw();
        return coefficients.compensatePressure(raw[0], coefficients.compensateTemperature(raw[1]));
    }

    /** Height in meters above the level where the pressure is referencePascals. */
    public double readAltitudeMeters(double referencePascals) {
        return Barometry.altitudeMeters(readPressurePascals(), referencePascals);
    }
}
