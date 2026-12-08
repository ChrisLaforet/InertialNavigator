package com.chrislaforetsoftware.device;

import org.junit.jupiter.api.Test;

import java.util.Optional;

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
    void givenNMEAString_whenEndsWithCarriageReturnLineFeed_thenReturnsLineWithoutLineEnding() {
        final Optional<String> line = I2CSupport.validateNMEALine("$GNVTG,,T,,M,0.252,N,0.466,K,A*3C\r\n");
        assertTrue(line.isPresent());
        assertEquals("$GNVTG,,T,,M,0.252,N,0.466,K,A*3C", line.get());
    }

    @Test
    void givenNMEAString_whenEndsWithCarriageReturnOnly_thenIsValid() {
        assertTrue(I2CSupport.validateNMEALine("$GNVTG,,T,,M,0.252,N,0.466,K,A*3C\r").isPresent());
    }

    @Test
    void givenNMEAString_whenCarriageReturnInsideSentence_thenReturnsOptionalEmpty() {
        assertTrue(I2CSupport.validateNMEALine("$GNVTG,,T,,M,0.252\r,N,0.466,K,A*3C").isEmpty());
    }

    @Test
    void givenNMEAString_whenNoChecksumDelimiter_thenReturnsOptionalEmpty() {
        assertTrue(I2CSupport.validateNMEALine("$GNVTG,,T,,M,0.252,N,0.466,K,A").isEmpty());
    }

    @Test
    void givenNMEAString_whenChecksumNotHexadecimal_thenReturnsOptionalEmpty() {
        assertTrue(I2CSupport.validateNMEALine("$GNVTG,,T,,M,0.252,N,0.466,K,A*ZZ").isEmpty());
    }

    @Test
    void givenNMEAString_whenChecksumHasSignOrWrongLength_thenReturnsOptionalEmpty() {
        assertTrue(I2CSupport.validateNMEALine("$GNVTG,,T,,M,0.252,N,0.466,K,A*+C").isEmpty());
        assertTrue(I2CSupport.validateNMEALine("$GNVTG,,T,,M,0.252,N,0.466,K,A*C").isEmpty());
        assertTrue(I2CSupport.validateNMEALine("$GNVTG,,T,,M,0.252,N,0.466,K,A*03C").isEmpty());
        assertTrue(I2CSupport.validateNMEALine("$GNVTG,,T,,M,0.252,N,0.466,K,A*").isEmpty());
    }

    @Test
    void givenNMEAString_whenLowerCaseChecksum_thenIsValid() {
        assertTrue(I2CSupport.validateNMEALine("$GNRMC,020232.00,V,,,,,,,081226,,,N*6d").isPresent());
    }

    @Test
    void givenSentencesCapturedFromTheReceiver_whenValidating_thenAllAreValid() {
        final String[] captured = {
            "$GNRMC,020232.00,V,,,,,,,081226,,,N*6D",
            "$GNVTG,,,,,,,,,N*2E",
            "$GNGGA,020232.00,,,,,0,03,4.65,,,,,,*4D",
            "$GNGSA,A,1,11,06,,,,,,,,,,,4.75,4.65,1.00*18",
            "$GNGSA,A,1,80,,,,,,,,,,,,4.75,4.65,1.00*16",
            "$GPGSV,2,1,06,04,08,059,07,05,13,205,,06,64,015,24,11,62,288,20*79",
            "$GPGSV,2,2,06,24,01,246,,25,13,319,*76",
            "$GLGSV,3,1,09,66,22,046,,67,31,109,,68,07,155,,73,33,308,*60",
            "$GLGSV,3,2,09,79,10,185,,80,46,232,26,81,20,060,,82,50,014,*64",
            "$GLGSV,3,3,09,83,36,294,*5D",
            "$GNGLL,,,,,020232.00,V,N*55",
            "$GNTXT,01,01,01,More than 100 frame errors, UART RX was disabled*70"
        };
        for (String sentence : captured) {
            assertTrue(I2CSupport.validateNMEALine(sentence + "\r\n").isPresent());
        }
    }

    @Test
    void givenGPSString_whenExtractingComponents_thenReturnsComponents() {
        final String [] components = I2CSupport.extractGPSComponents("$GNVTG,,T,,M,0.252,N,0.466,K,A*3C");
        assertEquals(10, components.length);
        assertEquals("GNVTG", components[0]);
        assertEquals("A", components[9]);
    }

}