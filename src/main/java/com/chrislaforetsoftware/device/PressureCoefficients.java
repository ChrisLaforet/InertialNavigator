package com.chrislaforetsoftware.device;

/**
 * The BMP388 factory calibration, and the compensation that turns raw readings into degrees C and pascals.
 * The scaling and the formulas are the floating point ones from the Bosch BMP388 datasheet (section 9).
 */
public class PressureCoefficients {

    private final double t1;
    private final double t2;
    private final double t3;
    private final double p1;
    private final double p2;
    private final double p3;
    private final double p4;
    private final double p5;
    private final double p6;
    private final double p7;
    private final double p8;
    private final double p9;
    private final double p10;
    private final double p11;

    /**
     * @param nvm the 21 bytes read from register 0x31 (T1) to 0x45 (P11), in register order
     */
    public PressureCoefficients(byte[] nvm) {
        if (nvm == null || nvm.length != PressureSensor.BMP388_CALIBRATION_LENGTH) {
            throw new IllegalArgumentException("The BMP388 calibration block is " + PressureSensor.BMP388_CALIBRATION_LENGTH + " bytes");
        }
        t1 = I2CSupport.toUnsignedInt16(nvm[0], nvm[1]) * 256.0;                       // / 2^-8
        t2 = I2CSupport.toUnsignedInt16(nvm[2], nvm[3]) / Math.pow(2, 30);
        t3 = nvm[4] / Math.pow(2, 48);
        p1 = (I2CSupport.toSignedInt16(nvm[5], nvm[6]) - Math.pow(2, 14)) / Math.pow(2, 20);
        p2 = (I2CSupport.toSignedInt16(nvm[7], nvm[8]) - Math.pow(2, 14)) / Math.pow(2, 29);
        p3 = nvm[9] / Math.pow(2, 32);
        p4 = nvm[10] / Math.pow(2, 37);
        p5 = I2CSupport.toUnsignedInt16(nvm[11], nvm[12]) * 8.0;                       // / 2^-3
        p6 = I2CSupport.toUnsignedInt16(nvm[13], nvm[14]) / Math.pow(2, 6);
        p7 = nvm[15] / Math.pow(2, 8);
        p8 = nvm[16] / Math.pow(2, 15);
        p9 = I2CSupport.toSignedInt16(nvm[17], nvm[18]) / Math.pow(2, 48);
        p10 = nvm[19] / Math.pow(2, 48);
        p11 = nvm[20] / Math.pow(2, 65);
    }

    /**
     * @param rawTemperature the 24 bit temperature reading
     * @return degrees Celsius (this is also the t_lin the pressure compensation needs)
     */
    public double compensateTemperature(long rawTemperature) {
        final double partial1 = rawTemperature - t1;
        final double partial2 = partial1 * t2;
        return partial2 + partial1 * partial1 * t3;
    }

    /**
     * @param rawPressure the 24 bit pressure reading
     * @param temperature degrees Celsius, from compensateTemperature taken at the same time
     * @return pascals
     */
    public double compensatePressure(long rawPressure, double temperature) {
        final double t2nd = temperature * temperature;
        final double t3rd = t2nd * temperature;

        final double out1 = p5 + p6 * temperature + p7 * t2nd + p8 * t3rd;
        final double out2 = rawPressure * (p1 + p2 * temperature + p3 * t2nd + p4 * t3rd);

        final double raw2nd = (double)rawPressure * rawPressure;
        final double raw3rd = raw2nd * rawPressure;
        final double out3 = raw2nd * (p9 + p10 * temperature) + raw3rd * p11;

        return out1 + out2 + out3;
    }
}
