package com.chrislaforetsoftware.device.ublox;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChecksumTest {

    // UBX-CFG-PRT poll for the DDC (I2C) port: B5 62 | 06 00 01 00 00 | 07 21
    @Test
    void givenCfgPrtPollForDdcPort_whenCalculating_thenMatchesKnownChecksum() {
        final byte[] message = {(byte) 0xb5, 0x62, 0x06, 0x00, 0x01, 0x00, 0x00, 0, 0};

        final Checksum checksum = Checksum.calculate(message, 2, 5);

        assertEquals(0x07, checksum.getCkA());
        assertEquals(0x21, checksum.getCkB());
    }

    // UBX-CFG-PRT poll for UART1: B5 62 | 06 00 01 00 01 | 08 22
    @Test
    void givenCfgPrtPollForUart1_whenCalculating_thenMatchesKnownChecksum() {
        final byte[] message = {(byte) 0xb5, 0x62, 0x06, 0x00, 0x01, 0x00, 0x01, 0, 0};

        final Checksum checksum = Checksum.calculate(message, 2, 5);

        assertEquals(0x08, checksum.getCkA());
        assertEquals(0x22, checksum.getCkB());
    }

    @Test
    void givenBytesAboveSevenBitRange_whenCalculating_thenTreatedAsUnsigned() {
        // 0xff, 0xff: ckA = 0xff, then 0xfe; ckB = 0xff, then 0xff + 0xfe = 0x1fd -> 0xfd
        final byte[] message = {(byte) 0xff, (byte) 0xff};

        final Checksum checksum = Checksum.calculate(message, 0, 2);

        assertEquals(0xfe, checksum.getCkA());
        assertEquals(0xfd, checksum.getCkB());
    }

    @Test
    void givenStartOffset_whenCalculating_thenSkipsLeadingBytes() {
        final byte[] message = {0x55, 0x66, 0x01, 0x02};

        final Checksum checksum = Checksum.calculate(message, 2, 2);

        // ckA: 1, 3; ckB: 1, 4
        assertEquals(3, checksum.getCkA());
        assertEquals(4, checksum.getCkB());
    }
}
