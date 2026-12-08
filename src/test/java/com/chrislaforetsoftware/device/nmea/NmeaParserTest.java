package com.chrislaforetsoftware.device.nmea;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.*;

class NmeaParserTest {

    // Captured from the BerryGPS-IMU indoors, with no fix
    private static final String RMC_NO_FIX = "$GNRMC,020232.00,V,,,,,,,081226,,,N*6D";
    private static final String GGA_NO_FIX = "$GNGGA,020232.00,,,,,0,03,4.65,,,,,,*4D";
    private static final String VTG = "$GNVTG,,,,,,,,,N*2E";

    // Fixes (the first two are the standard NMEA examples)
    private static final String RMC_FIX = "$GPRMC,123519,A,4807.038,N,01131.000,E,022.4,084.4,230394,003.1,W*6A";
    private static final String GGA_FIX = "$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*47";
    private static final String RMC_SOUTH_EAST = "$GNRMC,071423.00,A,3254.18201,S,15243.27916,E,0.252,,110721,,,A*71";
    private static final String GGA_SOUTH_WEST = "$GNGGA,071423.00,3254.18201,S,15243.27916,W,2,10,1.2,-12.5,M,-30.0,M,,*4A";

    private static final double TOLERANCE = 1e-6;

    @Test
    void givenRmcWithNoFix_whenParsing_thenNotValidAndNoPosition() {
        final Optional<RmcSentence> parsed = NmeaParser.parseRmc(RMC_NO_FIX);

        assertTrue(parsed.isPresent());
        final RmcSentence rmc = parsed.get();
        assertFalse(rmc.isValid());
        assertEquals(LocalTime.of(2, 2, 32), rmc.getTime().get());
        assertEquals(LocalDate.of(2026, 12, 8), rmc.getDate().get());
        assertFalse(rmc.getLatitude().isPresent());
        assertFalse(rmc.getLongitude().isPresent());
        assertFalse(rmc.getSpeedKnots().isPresent());
        assertFalse(rmc.getCourseDegrees().isPresent());
    }

    @Test
    void givenGgaWithNoFix_whenParsing_thenNoFixAndSatellitesStillReported() {
        final Optional<GgaSentence> parsed = NmeaParser.parseGga(GGA_NO_FIX);

        assertTrue(parsed.isPresent());
        final GgaSentence gga = parsed.get();
        assertFalse(gga.hasFix());
        assertEquals(0, gga.getFixQuality());
        assertEquals(3, gga.getSatellitesUsed());
        assertEquals(4.65, gga.getHorizontalDilution().getAsDouble(), TOLERANCE);
        assertEquals(LocalTime.of(2, 2, 32), gga.getTime().get());
        assertFalse(gga.getLatitude().isPresent());
        assertFalse(gga.getLongitude().isPresent());
        assertFalse(gga.getAltitudeMeters().isPresent());
    }

    @Test
    void givenRmcWithFix_whenParsing_thenReturnsPositionSpeedAndCourse() {
        final RmcSentence rmc = NmeaParser.parseRmc(RMC_FIX).get();

        assertTrue(rmc.isValid());
        assertEquals(LocalTime.of(12, 35, 19), rmc.getTime().get());
        assertEquals(LocalDate.of(1994, 3, 23), rmc.getDate().get());
        assertEquals(48.1173, rmc.getLatitude().getAsDouble(), TOLERANCE);
        assertEquals(11.5166667, rmc.getLongitude().getAsDouble(), TOLERANCE);
        assertEquals(22.4, rmc.getSpeedKnots().getAsDouble(), TOLERANCE);
        assertEquals(11.5235556, rmc.getSpeedMetersPerSecond().getAsDouble(), TOLERANCE);
        assertEquals(84.4, rmc.getCourseDegrees().getAsDouble(), TOLERANCE);
    }

    @Test
    void givenRmcInSouthernAndEasternHemispheres_whenParsing_thenLatitudeIsNegative() {
        final RmcSentence rmc = NmeaParser.parseRmc(RMC_SOUTH_EAST).get();

        assertTrue(rmc.isValid());
        assertEquals(LocalTime.of(7, 14, 23), rmc.getTime().get());
        assertEquals(LocalDate.of(2021, 7, 11), rmc.getDate().get());
        assertEquals(-32.9030335, rmc.getLatitude().getAsDouble(), TOLERANCE);
        assertEquals(152.7213193, rmc.getLongitude().getAsDouble(), TOLERANCE);
        assertFalse(rmc.getCourseDegrees().isPresent());
    }

    @Test
    void givenGgaWithFix_whenParsing_thenReturnsPositionAltitudeAndQuality() {
        final GgaSentence gga = NmeaParser.parseGga(GGA_FIX).get();

        assertTrue(gga.hasFix());
        assertEquals(1, gga.getFixQuality());
        assertEquals(8, gga.getSatellitesUsed());
        assertEquals(0.9, gga.getHorizontalDilution().getAsDouble(), TOLERANCE);
        assertEquals(48.1173, gga.getLatitude().getAsDouble(), TOLERANCE);
        assertEquals(11.5166667, gga.getLongitude().getAsDouble(), TOLERANCE);
        assertEquals(545.4, gga.getAltitudeMeters().getAsDouble(), TOLERANCE);
        assertEquals(46.9, gga.getGeoidSeparationMeters().getAsDouble(), TOLERANCE);
        assertEquals(LocalTime.of(12, 35, 19), gga.getTime().get());
    }

    @Test
    void givenGgaInSouthernAndWesternHemispheresBelowSeaLevel_whenParsing_thenSignsAreKept() {
        final GgaSentence gga = NmeaParser.parseGga(GGA_SOUTH_WEST).get();

        assertEquals(2, gga.getFixQuality());
        assertEquals(10, gga.getSatellitesUsed());
        assertEquals(-32.9030335, gga.getLatitude().getAsDouble(), TOLERANCE);
        assertEquals(-152.7213193, gga.getLongitude().getAsDouble(), TOLERANCE);
        assertEquals(-12.5, gga.getAltitudeMeters().getAsDouble(), TOLERANCE);
        assertEquals(-30.0, gga.getGeoidSeparationMeters().getAsDouble(), TOLERANCE);
    }

    @Test
    void givenLineEnding_whenParsing_thenStillParses() {
        assertTrue(NmeaParser.parseRmc(RMC_FIX + "\r\n").isPresent());
        assertTrue(NmeaParser.parseGga(GGA_FIX + "\r").isPresent());
    }

    @Test
    void givenDifferentSentenceType_whenParsing_thenReturnsEmpty() {
        assertTrue(NmeaParser.parseRmc(VTG).isEmpty());
        assertTrue(NmeaParser.parseGga(RMC_FIX).isEmpty());
        assertTrue(NmeaParser.parseRmc(GGA_FIX).isEmpty());
    }

    @Test
    void givenBadChecksum_whenParsing_thenReturnsEmpty() {
        final String damaged = RMC_FIX.replace("4807.038", "4807.039");

        assertTrue(NmeaParser.parseRmc(damaged).isEmpty());
    }

    @Test
    void givenGarbage_whenParsing_thenReturnsEmpty() {
        assertTrue(NmeaParser.parseRmc("").isEmpty());
        assertTrue(NmeaParser.parseRmc("garbage").isEmpty());
        assertTrue(NmeaParser.parseGga("$").isEmpty());
        assertTrue(NmeaParser.parseGga("$*00").isEmpty());
    }

    @Test
    void givenDdmmValue_whenConvertingToDecimalDegrees_thenHemisphereSetsSign() {
        assertEquals(48.1173, NmeaParser.toDecimalDegrees("4807.038", "N", 2, 90).getAsDouble(), TOLERANCE);
        assertEquals(-48.1173, NmeaParser.toDecimalDegrees("4807.038", "S", 2, 90).getAsDouble(), TOLERANCE);
        assertEquals(11.5166667, NmeaParser.toDecimalDegrees("01131.000", "E", 3, 180).getAsDouble(), TOLERANCE);
        assertEquals(-11.5166667, NmeaParser.toDecimalDegrees("01131.000", "W", 3, 180).getAsDouble(), TOLERANCE);
    }

    @Test
    void givenMalformedOrOutOfRangeValue_whenConvertingToDecimalDegrees_thenReturnsEmpty() {
        assertFalse(NmeaParser.toDecimalDegrees("", "N", 2, 90).isPresent());
        assertFalse(NmeaParser.toDecimalDegrees("NaN", "N", 2, 90).isPresent());
        assertFalse(NmeaParser.toDecimalDegrees("48e7.038", "N", 2, 90).isPresent());
        assertFalse(NmeaParser.toDecimalDegrees("4860.000", "N", 2, 90).isPresent());      // 60 minutes
        assertFalse(NmeaParser.toDecimalDegrees("9100.000", "N", 2, 90).isPresent());      // latitude over 90
        assertFalse(NmeaParser.toDecimalDegrees("4807.038", "", 2, 90).isPresent());
        assertFalse(NmeaParser.toDecimalDegrees("4807.038", "X", 2, 90).isPresent());
        assertFalse(NmeaParser.toDecimalDegrees("4807.038", "N", 3, 180).isPresent());      // wrong digit count
    }

    @Test
    void givenTimeWithFraction_whenParsing_thenKeepsFraction() {
        assertEquals(LocalTime.of(2, 2, 32, 500000000), NmeaParser.parseTime("020232.50").get());
        assertEquals(LocalTime.of(2, 2, 32), NmeaParser.parseTime("020232").get());
    }

    @Test
    void givenInvalidTime_whenParsing_thenReturnsEmpty() {
        assertFalse(NmeaParser.parseTime("").isPresent());
        assertFalse(NmeaParser.parseTime("250000.00").isPresent());
        assertFalse(NmeaParser.parseTime("0202").isPresent());
    }

    @Test
    void givenTwoDigitYear_whenParsingDate_thenPivotsAtGpsEpoch() {
        assertEquals(LocalDate.of(1994, 3, 23), NmeaParser.parseDate("230394").get());
        assertEquals(LocalDate.of(1980, 1, 6), NmeaParser.parseDate("060180").get());
        assertEquals(LocalDate.of(2026, 12, 8), NmeaParser.parseDate("081226").get());
        assertEquals(LocalDate.of(2000, 1, 1), NmeaParser.parseDate("010100").get());
    }

    @Test
    void givenInvalidDate_whenParsing_thenReturnsEmpty() {
        assertFalse(NmeaParser.parseDate("").isPresent());
        assertFalse(NmeaParser.parseDate("320126").isPresent());
        assertFalse(NmeaParser.parseDate("011326").isPresent());
    }
}
