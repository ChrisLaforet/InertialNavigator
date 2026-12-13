package com.chrislaforetsoftware.device;

public class PressureSensor extends I2CBuilder {

    public static final int I2C_ADD_BMP388_AD0_LOW = 0x76;
    public static final int I2C_ADD_BMP388_AD0_HIGH = 0x77;
    public static final int I2C_ADD_BMP388 = I2C_ADD_BMP388_AD0_HIGH;

    public static final int BMP388_REG_ADD_WIA = 0x00;
    public static final int BMP388_REG_VAL_WIA = 0x50;

    public static final int BMP388_REG_ADD_ERR = 0x02;
    public static final int BMP388_REG_VAL_FATAL_ERR = 0x01;
    public static final int BMP388_REG_VAL_CMD_ERR = 0x02;
    public static final int BMP388_REG_VAL_CONF_ERR = 0x04;

    public static final int BMP388_REG_ADD_STATUS = 0x03;
    public static final int BMP388_REG_VAL_CMD_RDY = 0x10;
    public static final int BMP388_REG_VAL_DRDY_PRESS = 0x20;
    public static final int BMP388_REG_VAL_DRDY_TEMP = 0x40;

    public static final int BMP388_REG_ADD_CMD = 0x7E;
    public static final int BMP388_REG_VAL_EXTMODE_EN = 0x34;
    public static final int BMP388_REG_VAL_FIFI_FLUSH = 0xB0;
    public static final int BMP388_REG_VAL_SOFT_RESET = 0xB6;

    public static final int BMP388_REG_ADD_PWR_CTRL = 0x1B;
    public static final int BMP388_REG_VAL_PRESS_EN = 0x01;
    public static final int BMP388_REG_VAL_TEMP_EN = 0x02;
    public static final int BMP388_REG_VAL_NORMAL_MODE = 0x30;

    // OSR (0x1C): bits 2:0 pressure oversampling, bits 5:3 temperature oversampling (0 = x1, 1 = x2, 2 = x4, 3 = x8 ...)
    public static final int BMP388_REG_ADD_OSR = 0x1C;
    // ODR (0x1D): output data rate selection, 0x00 = 200 Hz, each step halves it (0x02 = 50 Hz)
    public static final int BMP388_REG_ADD_ODR = 0x1D;
    // CONFIG (0x1F): bits 3:1 IIR filter coefficient (0 = off, 1 = 1, 2 = 3, 3 = 7 ...)
    public static final int BMP388_REG_ADD_CONFIG = 0x1F;

    public static final int BMP388_REG_ADD_PRESS_XLSB = 0x04;
    public static final int BMP388_REG_ADD_PRESS_LSB = 0x05;
    public static final int BMP388_REG_ADD_PRESS_MSB = 0x06;
    public static final int BMP388_REG_ADD_TEMP_XLSB = 0x07;
    public static final int BMP388_REG_ADD_TEMP_LSB = 0x08;
    public static final int BMP388_REG_ADD_TEMP_MSB = 0x09;

    // The factory calibration block: 21 bytes from T1 (0x31) to P11 (0x45)
    public static final int BMP388_REG_ADD_CALIBRATION_START = 0x31;
    public static final int BMP388_CALIBRATION_LENGTH = 21;

    public static final int BMP388_REG_ADD_T1_LSB = 0x31;
    public static final int BMP388_REG_ADD_T1_MSB = 0x32;
    public static final int BMP388_REG_ADD_T2_LSB = 0x33;
    public static final int BMP388_REG_ADD_T2_MSB = 0x34;
    public static final int BMP388_REG_ADD_T3 = 0x35;
    public static final int BMP388_REG_ADD_P1_LSB = 0x36;
    public static final int BMP388_REG_ADD_P1_MSB = 0x37;
    public static final int BMP388_REG_ADD_P2_LSB = 0x38;
    public static final int BMP388_REG_ADD_P2_MSB = 0x39;
    public static final int BMP388_REG_ADD_P3 = 0x3A;
    public static final int BMP388_REG_ADD_P4 = 0x3B;
    public static final int BMP388_REG_ADD_P5_LSB = 0x3C;
    public static final int BMP388_REG_ADD_P5_MSB = 0x3D;
    public static final int BMP388_REG_ADD_P6_LSB = 0x3E;
    public static final int BMP388_REG_ADD_P6_MSB = 0x3F;
    public static final int BMP388_REG_ADD_P7 = 0x40;
    public static final int BMP388_REG_ADD_P8 = 0x41;
    public static final int BMP388_REG_ADD_P9_LSB = 0x42;
    public static final int BMP388_REG_ADD_P9_MSB = 0x43;
    public static final int BMP388_REG_ADD_P10 = 0x44;
    public static final int BMP388_REG_ADD_P11 = 0x45;

    public PressureSensor(int busNumber, int address) {
        super(busNumber, address);
    }

    /**
     * Used by unit tests to supply a simulated bus.
     */
    protected PressureSensor(I2CBus bus, int address) {
        super(bus, address);
    }

    @Override
    public String getDeviceName() {
        return "PressureSensor";
    }
}
