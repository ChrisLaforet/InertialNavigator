package com.chrislaforetsoftware.device;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PressureCoefficientsTest {

    // Register order from 0x31: T1 T2 T3 P1 P2 P3 P4 P5 P6 P7 P8 P9 P10 P11
    static byte[] block(int t1, int t2, int t3, int p1, int p2, int p3, int p4, int p5, int p6, int p7, int p8, int p9, int p10, int p11) {
        final byte[] nvm = new byte[21];
        put16(nvm, 0, t1);
        put16(nvm, 2, t2);
        nvm[4] = (byte)t3;
        put16(nvm, 5, p1);
        put16(nvm, 7, p2);
        nvm[9] = (byte)p3;
        nvm[10] = (byte)p4;
        put16(nvm, 11, p5);
        put16(nvm, 13, p6);
        nvm[15] = (byte)p7;
        nvm[16] = (byte)p8;
        put16(nvm, 17, p9);
        nvm[19] = (byte)p10;
        nvm[20] = (byte)p11;
        return nvm;
    }

    private static void put16(byte[] bytes, int offset, int value) {
        bytes[offset] = (byte)(value & 0xff);
        bytes[offset + 1] = (byte)((value >> 8) & 0xff);
    }

    /** Only T1, T2 and P1 matter: 25 C from a raw count of 1,000,000 above T1, and 100 kPa from 16,000,000 counts. */
    static byte[] simpleBlock() {
        return block(0, 26844, 0, 16384 + 6554, 16384, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    @Test
    void givenOnlyT2_whenCompensatingTemperature_thenItIsTheCountsAboveT1TimesT2() {
        final PressureCoefficients coefficients = new PressureCoefficients(simpleBlock());

        assertEquals(25.0, coefficients.compensateTemperature(1_000_000), 0.001);
        assertEquals(0.0, coefficients.compensateTemperature(0), 1e-9);
    }

    @Test
    void givenT1_whenCompensatingTemperature_thenT1IsScaledBy256() {
        final byte[] nvm = block(10, 26844, 0, 16384, 16384, 0, 0, 0, 0, 0, 0, 0, 0, 0);

        assertEquals(0.0, new PressureCoefficients(nvm).compensateTemperature(2560), 1e-9);
    }

    @Test
    void givenOnlyP1_whenCompensatingPressure_thenItIsTheRawCountsTimesP1() {
        final PressureCoefficients coefficients = new PressureCoefficients(simpleBlock());

        assertEquals(100000.0, coefficients.compensatePressure(16_000_000, 25.0), 20.0);
    }

    @Test
    void givenEveryCoefficientSet_whenCompensating_thenMatchesTheDatasheetFormulaWorkedOutAlone() {
        // mixed signs and the unsigned 0xfff0 cases on purpose
        final byte[] nvm = block(0x6a40, 0xfff0, -3, 0x4123, 0x3f10, -7, 12, 0xc000, 0x8123, -90, 55, -1234, -10, 3);
        final PressureCoefficients coefficients = new PressureCoefficients(nvm);

        final double t1 = 0x6a40 / 0.00390625;
        final double t2 = 0xfff0 / 1073741824.0;
        final double t3 = -3 / 281474976710656.0;
        final double p1 = (0x4123 - 16384) / 1048576.0;
        final double p2 = (0x3f10 - 16384) / 536870912.0;
        final double p3 = -7 / 4294967296.0;
        final double p4 = 12 / 137438953472.0;
        final double p5 = 0xc000 / 0.125;
        final double p6 = 0x8123 / 64.0;
        final double p7 = -90 / 256.0;
        final double p8 = 55 / 32768.0;
        final double p9 = -1234 / 281474976710656.0;
        final double p10 = -10 / 281474976710656.0;
        final double p11 = 3 / 36893488147419103232.0;

        final long rawTemperature = 7_000_000;
        final long rawPressure = 8_500_000;
        final double d = rawTemperature - t1;
        final double tLin = d * t2 + d * d * t3;
        final double expectedPressure =
                (p5 + p6 * tLin + p7 * tLin * tLin + p8 * tLin * tLin * tLin)
                + rawPressure * (p1 + p2 * tLin + p3 * tLin * tLin + p4 * tLin * tLin * tLin)
                + (double)rawPressure * rawPressure * (p9 + p10 * tLin)
                + Math.pow(rawPressure, 3) * p11;

        assertEquals(tLin, coefficients.compensateTemperature(rawTemperature), 1e-9);
        assertEquals(expectedPressure, coefficients.compensatePressure(rawPressure, tLin), Math.abs(expectedPressure) * 1e-12 + 1e-9);
    }

    @Test
    void givenWrongLengthBlock_whenCreating_thenItIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PressureCoefficients(new byte[20]));
        assertThrows(IllegalArgumentException.class, () -> new PressureCoefficients(null));
    }
}
