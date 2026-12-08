package com.chrislaforetsoftware.device;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class I2CSupportTest {

    @Test
    void givenNMEAString_whenMultipleDollarSigns_thenReturnsOptionalEmpty() {
        assertTrue(I2CSupport.validateNMEALine("$abscde$").isEmpty());
    }

    @Test
    void givenNMEAString_whenNotInitiatedWithDollarSign_thenReturnsOptionalEmpty() {
        assertTrue(I2CSupport.validateNMEALine("noDollar").isEmpty());
    }

    @Test
    void givenNMEAString_whenLongerThan84Chars_thenReturnsOptionalEmpty() {
        assertTrue(I2CSupport.validateNMEALine("$123456789012345678901234567890123456789012345678901234567890123456789012345678901234567890").isEmpty());
    }

    @Test
    void givenNMEAString_whenContainsIllegalChar_thenReturnsOptionalEmpty() {
        assertTrue(I2CSupport.validateNMEALine("$012345\n").isEmpty());
    }

    @Test
    void givenNMEAString_whenContainsValueOftxbuf_thenReturnsOptionalEmpty() {
        assertTrue(I2CSupport.validateNMEALine("$012345txbufabc").isEmpty());
    }

    @Test
    void givenNMEAString_whenContainValidString_thenReturnsString() {
        assertTrue(I2CSupport.validateNMEALine("$GNVTG,,T,,M,0.252,N,0.466,K,A*3C").isPresent());
    }

    @Test
    void givenNMEAString_whenContainValidString2_thenReturnsString() {
        assertTrue(I2CSupport.validateNMEALine("$GNGSA,A,3,30,14,07,17,13,19,15,,,,,,1.66,1.01,1.31*17").isPresent());
    }

    @Test
    void givenNMEAString_whenContainInvalidString_thenReturnsString() {
        assertFalse(I2CSupport.validateNMEALine("$GNRMC,071423.00,A,3254.18201,S,15243.27916,E,0.252,,110721,,,A*72").isPresent());
    }

    @Test
    void givenTwoBytes_whenConvertingToUnsignedInt16_thenLittleEndianValue() {
        assertEquals(0x1234, I2CSupport.toUnsignedInt16((byte)0x34, (byte)0x12));
    }

    @Test
    void givenHighByteAbove0x7f_whenConvertingToUnsignedInt16_thenNotNegative() {
        assertEquals(0x8000, I2CSupport.toUnsignedInt16((byte)0x00, (byte)0x80));
        assertEquals(0xffff, I2CSupport.toUnsignedInt16((byte)0xff, (byte)0xff));
    }

    @Test
    void givenTwoBytes_whenConvertingToSignedInt16_thenTwosComplementValue() {
        assertEquals(-1, I2CSupport.toSignedInt16((byte)0xff, (byte)0xff));
        assertEquals(-32768, I2CSupport.toSignedInt16((byte)0x00, (byte)0x80));
        assertEquals(32767, I2CSupport.toSignedInt16((byte)0xff, (byte)0x7f));
        assertEquals(0, I2CSupport.toSignedInt16((byte)0x00, (byte)0x00));
    }

    @Test
    void givenFourBytes_whenConvertingToUnsignedInt32_thenLittleEndianValue() {
        assertEquals(0x12345678L, I2CSupport.toUnsignedInt32((byte)0x78, (byte)0x56, (byte)0x34, (byte)0x12));
    }

    @Test
    void givenTopBitSet_whenConvertingToUnsignedInt32_thenNotNegative() {
        assertEquals(2147483648L, I2CSupport.toUnsignedInt32((byte)0x00, (byte)0x00, (byte)0x00, (byte)0x80));
        assertEquals(4294967295L, I2CSupport.toUnsignedInt32((byte)0xff, (byte)0xff, (byte)0xff, (byte)0xff));
    }

    @Test
    void givenFourBytes_whenConvertingToSignedInt32_thenTwosComplementValue() {
        assertEquals(-1L, I2CSupport.toSignedInt32((byte)0xff, (byte)0xff, (byte)0xff, (byte)0xff));
        assertEquals(-2147483648L, I2CSupport.toSignedInt32((byte)0x00, (byte)0x00, (byte)0x00, (byte)0x80));
        assertEquals(2147483647L, I2CSupport.toSignedInt32((byte)0xff, (byte)0xff, (byte)0xff, (byte)0x7f));
    }

    @Test
    void givenGPSString_whenExtractingComponents_thenReturnsComponents() {
        final String [] components = I2CSupport.extractGPSComponents("$GNVTG,,T,,M,0.252,N,0.466,K,A*3C");
        assertEquals(10, components.length);
        assertEquals("GNVTG", components[0]);
        assertEquals("A", components[9]);
    }

}