package com.chrislaforetsoftware.device;

import java.util.Optional;

public class I2CSupport {

    private I2CSupport() {
        // maintains this class as a static class
    }

    // Byte assembly.  Java bytes are signed, so every byte is masked with 0xff before shifting.

    public static int toUnsignedInt16(byte lsb, byte msb) {
        return ((msb & 0xff) << 8) | (lsb & 0xff);
    }

    public static int toSignedInt16(byte lsb, byte msb) {
        return (short)toUnsignedInt16(lsb, msb);
    }

    public static long toUnsignedInt32(byte b0, byte b1, byte b2, byte b3) {
        return ((long)(b3 & 0xff) << 24) | ((long)(b2 & 0xff) << 16) | ((long)(b1 & 0xff) << 8) | (long)(b0 & 0xff);
    }

    public static long toSignedInt32(byte b0, byte b1, byte b2, byte b3) {
        return (int)toUnsignedInt32(b0, b1, b2, b3);
    }

    private static int countOccurrencesIn(String line, char ch) {
        return line.length() - line.replace("$", "").length();
    }

    public static Optional<String> validateNMEALine(String line) {
        // checks for I2C clock stretching bug in NMEA line
        if (line.length() < 1 ||
                !line.startsWith("$") ||
                countOccurrencesIn(line, '$') != 1 ||
                line.length() >= 84) {
            return Optional.empty();
        }

        for (char ch : line.toCharArray()) {
            int value = (int)ch;
            if (value != 0xd && (value < 32 || value > 122)) {
                return Optional.empty();
            }
        }

        if (line.contains("txbuf")) {
            return Optional.empty();
        }

        // split twice to get $ line and checksum
        String[] parts = line.split("\\*", 2);

        int checkSum = 0;
        for (char ch : parts[0].substring(1).toCharArray()) {       // remove $ and checksum
            checkSum ^= (int)ch;
        }

        if (checkSum != Integer.parseInt(parts[1], 16)) {
            return Optional.empty();
        }
        return Optional.of(line);
    }

    public static String[] extractGPSComponents(String line) {
        String[] parts = line.split("\\*", 2);
        return parts[0].substring(1).split(",");
    }

    public static String[] validateNMEALineAndExtractGPSComponents(String line) {
        final Optional<String> validated = validateNMEALine(line);
        if (validated.isEmpty()) {
            return new String[0];
        }
        return extractGPSComponents(validated.get());
    }
}
