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
        return line.length() - line.replace(String.valueOf(ch), "").length();
    }

    private static String stripLineEnding(String line) {
        int end = line.length();
        while (end > 0 && (line.charAt(end - 1) == '\r' || line.charAt(end - 1) == '\n')) {
            end--;
        }
        return line.substring(0, end);
    }

    /**
     * Validates an NMEA sentence and returns it without its line ending (CR and/or LF), or empty if it
     * is not a well formed sentence with a correct checksum.
     */
    public static Optional<String> validateNMEALine(String line) {
        // the line ending is not part of the sentence (or its checksum)
        final String sentence = stripLineEnding(line);

        // checks for I2C clock stretching bug in NMEA line
        if (sentence.length() < 1 ||
                !sentence.startsWith("$") ||
                countOccurrencesIn(sentence, '$') != 1 ||
                sentence.length() >= 84) {
            return Optional.empty();
        }

        for (char ch : sentence.toCharArray()) {
            int value = (int)ch;
            if (value < 32 || value > 122) {
                return Optional.empty();
            }
        }

        if (sentence.contains("txbuf")) {
            return Optional.empty();
        }

        // split twice to get $ line and checksum
        String[] parts = sentence.split("\\*", 2);
        if (parts.length != 2 || !parts[1].matches("[0-9A-Fa-f]{2}")) {
            return Optional.empty();
        }

        int checkSum = 0;
        for (char ch : parts[0].substring(1).toCharArray()) {       // remove $ and checksum
            checkSum ^= (int)ch;
        }

        if (checkSum != Integer.parseInt(parts[1], 16)) {
            return Optional.empty();
        }
        return Optional.of(sentence);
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
