package com.chrislaforetsoftware.device.nmea;

import com.chrislaforetsoftware.device.I2CSupport;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.OptionalDouble;

public class NmeaParser {

    private static final int LATITUDE_DEGREE_DIGITS = 2;
    private static final int LONGITUDE_DEGREE_DIGITS = 3;
    private static final double MAXIMUM_LATITUDE = 90.0;
    private static final double MAXIMUM_LONGITUDE = 180.0;
    private static final double MINUTES_PER_DEGREE = 60.0;
    private static final int NANOSECOND_DIGITS = 9;

    // NMEA dates have a two digit year.  GPS started in 1980, so 80-99 is 1980-1999 and 00-79 is 2000-2079.
    private static final int FIRST_GPS_YEAR_DIGITS = 80;

    private NmeaParser() {
        // maintains this class as a static class
    }

    /**
     * Parses an RMC sentence (from any talker, e.g. GPRMC or GNRMC).  Returns empty if the line is not
     * a valid NMEA sentence (including its checksum) or is not an RMC sentence.
     */
    public static Optional<RmcSentence> parseRmc(String line) {
        final String[] components = validatedComponents(line, "RMC");
        if (components.length == 0) {
            return Optional.empty();
        }

        return Optional.of(new RmcSentence(
            "A".equals(field(components, 2)),
            parseTime(field(components, 1)),
            parseDate(field(components, 9)),
            toDecimalDegrees(field(components, 3), field(components, 4), LATITUDE_DEGREE_DIGITS, MAXIMUM_LATITUDE),
            toDecimalDegrees(field(components, 5), field(components, 6), LONGITUDE_DEGREE_DIGITS, MAXIMUM_LONGITUDE),
            parseNumber(field(components, 7)),
            parseNumber(field(components, 8))));
    }

    /**
     * Parses a GGA sentence (from any talker, e.g. GPGGA or GNGGA).  Returns empty if the line is not
     * a valid NMEA sentence (including its checksum) or is not a GGA sentence.
     */
    public static Optional<GgaSentence> parseGga(String line) {
        final String[] components = validatedComponents(line, "GGA");
        if (components.length == 0) {
            return Optional.empty();
        }

        return Optional.of(new GgaSentence(
            parseTime(field(components, 1)),
            toDecimalDegrees(field(components, 2), field(components, 3), LATITUDE_DEGREE_DIGITS, MAXIMUM_LATITUDE),
            toDecimalDegrees(field(components, 4), field(components, 5), LONGITUDE_DEGREE_DIGITS, MAXIMUM_LONGITUDE),
            parseInteger(field(components, 6)),
            parseInteger(field(components, 7)),
            parseNumber(field(components, 8)),
            parseNumber(field(components, 9)),
            parseNumber(field(components, 11))));
    }

    /**
     * Converts NMEA ddmm.mmmm (latitude) or dddmm.mmmm (longitude) plus N/S/E/W to signed decimal degrees.
     * Returns empty for a blank or malformed value, a bad hemisphere or a value out of range.
     */
    public static OptionalDouble toDecimalDegrees(String value, String hemisphere, int degreeDigits, double maximumDegrees) {
        if (!value.matches("\\d{" + degreeDigits + "}\\d{2}(\\.\\d+)?")) {
            return OptionalDouble.empty();
        }

        final double degrees = Double.parseDouble(value.substring(0, degreeDigits));
        final double minutes = Double.parseDouble(value.substring(degreeDigits));
        if (minutes >= MINUTES_PER_DEGREE) {
            return OptionalDouble.empty();
        }

        final double decimalDegrees = degrees + minutes / MINUTES_PER_DEGREE;
        if (decimalDegrees > maximumDegrees) {
            return OptionalDouble.empty();
        }

        switch (hemisphere) {
            case "N":
            case "E":
                return OptionalDouble.of(decimalDegrees);
            case "S":
            case "W":
                return OptionalDouble.of(-decimalDegrees);
            default:
                return OptionalDouble.empty();
        }
    }

    /**
     * Parses hhmmss or hhmmss.ss (UTC).
     */
    public static Optional<LocalTime> parseTime(String value) {
        if (!value.matches("\\d{6}(\\.\\d+)?")) {
            return Optional.empty();
        }

        try {
            final int hour = Integer.parseInt(value.substring(0, 2));
            final int minute = Integer.parseInt(value.substring(2, 4));
            final int second = Integer.parseInt(value.substring(4, 6));
            return Optional.of(LocalTime.of(hour, minute, second, parseNanoseconds(value)));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    /**
     * Parses ddmmyy (UTC).
     */
    public static Optional<LocalDate> parseDate(String value) {
        if (!value.matches("\\d{6}")) {
            return Optional.empty();
        }

        try {
            final int day = Integer.parseInt(value.substring(0, 2));
            final int month = Integer.parseInt(value.substring(2, 4));
            final int yearDigits = Integer.parseInt(value.substring(4, 6));
            final int year = yearDigits >= FIRST_GPS_YEAR_DIGITS ? 1900 + yearDigits : 2000 + yearDigits;
            return Optional.of(LocalDate.of(year, month, day));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    private static int parseNanoseconds(String time) {
        if (time.length() <= 7) {
            return 0;
        }

        final StringBuilder digits = new StringBuilder(time.substring(7));
        while (digits.length() < NANOSECOND_DIGITS) {
            digits.append('0');
        }
        return Integer.parseInt(digits.substring(0, NANOSECOND_DIGITS));
    }

    private static OptionalDouble parseNumber(String value) {
        if (!value.matches("-?\\d+(\\.\\d+)?")) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(Double.parseDouble(value));
    }

    private static int parseInteger(String value) {
        if (!value.matches("\\d{1,9}")) {
            return 0;
        }
        return Integer.parseInt(value);
    }

    private static String[] validatedComponents(String line, String sentenceType) {
        final Optional<String> validated = I2CSupport.validateNMEALine(line);
        if (validated.isEmpty()) {
            return new String[0];
        }

        // the first component is the talker plus the sentence type, e.g. GNRMC
        final String[] components = I2CSupport.extractGPSComponents(validated.get());
        if (components[0].length() != 5 || !components[0].endsWith(sentenceType)) {
            return new String[0];
        }
        return components;
    }

    // Java drops trailing empty fields when splitting, so a field past the end is an empty field.
    private static String field(String[] components, int index) {
        if (index < components.length) {
            return components[index];
        }
        return "";
    }
}
