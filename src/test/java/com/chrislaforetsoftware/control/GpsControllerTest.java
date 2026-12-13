package com.chrislaforetsoftware.control;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class GpsControllerTest {

    private static final String RMC_NO_FIX = "$GNRMC,020232.00,V,,,,,,,081226,,,N*6D";
    private static final String GGA_NO_FIX = "$GNGGA,020232.00,,,,,0,03,4.65,,,,,,*4D";
    private static final String VTG = "$GNVTG,,,,,,,,,N*2E";
    private static final String GGA_THREE_SATELLITES_POOR_HDOP = "$GNGGA,004517.00,3604.43700,N,07927.25700,W,1,03,18.94,206.1,M,-33.0,M,,*42";
    private static final String GGA_FIVE_SATELLITES_HDOP_5_5 = "$GNGGA,004444.00,3604.43740,N,07927.22600,W,1,05,5.50,203.7,M,-33.0,M,,*76";
    private static final String GGA_FOUR_SATELLITES_HDOP_5_0 = "$GNGGA,004444.00,3604.43740,N,07927.22600,W,1,04,5.00,203.7,M,-33.0,M,,*72";
    private static final String RMC_FIX = "$GPRMC,123519,A,4807.038,N,01131.000,E,022.4,084.4,230394,003.1,W*6A";
    private static final String GGA_FIX = "$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*47";

    private static String crlf(String sentence) {
        return sentence + "\r\n";
    }

    @Test
    void givenNothingWaiting_whenPolling_thenReturnsNoLinesAndDoesNotRead() {
        final FakeGpsPort port = new FakeGpsPort();
        final GpsController controller = new GpsController(port);

        assertTrue(controller.poll().isEmpty());
        assertEquals(0, port.getReadStreamCalls());
        assertEquals(0, controller.getErrorCount());
    }

    @Test
    void givenSentencesWaiting_whenPolling_thenReturnsThemWithoutLineEndings() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(RMC_NO_FIX) + crlf(VTG) + crlf(GGA_NO_FIX));
        final GpsController controller = new GpsController(port);

        final List<String> lines = controller.poll();

        assertEquals(3, lines.size());
        assertEquals(RMC_NO_FIX, lines.get(0));
        assertEquals(GGA_NO_FIX, lines.get(2));
    }

    @Test
    void givenNoFixSentences_whenPolling_thenLatestAreKeptAndHasFixIsFalse() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(RMC_NO_FIX) + crlf(GGA_NO_FIX));
        final GpsController controller = new GpsController(port);

        controller.poll();

        assertFalse(controller.getLatestRmc().get().isValid());
        assertEquals(3, controller.getLatestGga().get().getSatellitesUsed());
        assertFalse(controller.hasFix());
    }

    @Test
    void givenFixSentences_whenPolling_thenHasFixAndPositionAvailable() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(RMC_FIX) + crlf(GGA_FIX));
        final GpsController controller = new GpsController(port);

        controller.poll();

        assertTrue(controller.hasFix());
        assertEquals(48.1173, controller.getLatestRmc().get().getLatitude().getAsDouble(), 1e-6);
        assertEquals(545.4, controller.getLatestGga().get().getAltitudeMeters().getAsDouble(), 1e-6);
    }

    @Test
    void givenNewSentence_whenPolling_thenLatestIsReplaced() {
        final FakeGpsPort port = new FakeGpsPort();
        final GpsController controller = new GpsController(port);
        port.load(crlf(GGA_NO_FIX));
        controller.poll();
        assertFalse(controller.hasFix());

        port.load(crlf(GGA_FIX));
        controller.poll();

        assertTrue(controller.hasFix());
    }

    @Test
    void givenSentenceSplitAcrossPolls_whenPolling_thenReturnedOnceComplete() {
        final FakeGpsPort port = new FakeGpsPort();
        final GpsController controller = new GpsController(port);

        port.load(RMC_FIX.substring(0, 30));
        assertTrue(controller.poll().isEmpty());

        port.load(RMC_FIX.substring(30) + "\r\n");
        final List<String> lines = controller.poll();

        assertEquals(1, lines.size());
        assertEquals(RMC_FIX, lines.get(0));
    }

    @Test
    void givenMoreThanOneReadWaiting_whenPolling_thenReadsInPiecesAndKeepsEverySentence() {
        final FakeGpsPort port = new FakeGpsPort();
        final StringBuilder burst = new StringBuilder();
        for (int count = 0; count < 12; count++) {
            burst.append(crlf(RMC_FIX));
        }
        port.load(burst.toString());       // about 900 bytes
        final GpsController controller = new GpsController(port);

        final List<String> lines = controller.poll();

        assertEquals(12, lines.size());
        assertTrue(port.getReadStreamCalls() > 1);
    }

    @Test
    void givenCorruptedSentence_whenPolling_thenDroppedAndCounted() {
        final FakeGpsPort port = new FakeGpsPort();
        final String damaged = RMC_FIX.replace("4807.038", "4807.039");
        port.load(crlf(damaged) + crlf(VTG));
        final GpsController controller = new GpsController(port);

        final List<String> lines = controller.poll();

        assertEquals(1, lines.size());
        assertEquals(VTG, lines.get(0));
        assertEquals(1, controller.getRejectedLineCount());
        assertFalse(controller.getLatestRmc().isPresent());
    }

    @Test
    void givenIoError_whenPolling_thenReturnsNothingCountsErrorAndRecoversNextPoll() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(VTG));
        port.failNextReads(1);
        final GpsController controller = new GpsController(port);

        assertTrue(controller.poll().isEmpty());
        assertEquals(1, controller.getErrorCount());

        final List<String> lines = controller.poll();
        assertEquals(1, lines.size());
    }

    @Test
    void givenIoErrorMidSentence_whenPolling_thenSentenceCompletesOnceTheBusRecovers() {
        final FakeGpsPort port = new FakeGpsPort();
        final GpsController controller = new GpsController(port);
        port.load(VTG.substring(0, 10));
        controller.poll();                  // half a sentence is now held
        port.failNextReads(1);
        controller.poll();                  // error: nothing read, the held half is still good

        port.load(VTG.substring(10) + "\r\n" + crlf(VTG));
        final List<String> lines = controller.poll();

        assertEquals(2, lines.size());
        assertEquals(VTG, lines.get(0));
        assertEquals(VTG, lines.get(1));
        assertEquals(0, controller.getRejectedLineCount());
    }

    @Test
    void givenByteLostMidSentence_whenPolling_thenDamagedSentenceIsRejectedAndNextOneIsRead() {
        final FakeGpsPort port = new FakeGpsPort();
        final GpsController controller = new GpsController(port);
        final String missingOneByte = VTG.substring(0, 12) + VTG.substring(13);
        port.load(crlf(missingOneByte) + crlf(RMC_FIX));

        final List<String> lines = controller.poll();

        assertEquals(1, lines.size());
        assertEquals(RMC_FIX, lines.get(0));
        assertEquals(1, controller.getRejectedLineCount());
    }

    @Test
    void givenNoSentencesYet_whenCheckingGoodFix_thenFalse() {
        assertFalse(new GpsController(new FakeGpsPort()).hasGoodFix());
    }

    @Test
    void givenFixWithPlentyOfSatellitesAndLowHdop_whenCheckingGoodFix_thenTrue() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(GGA_FIX));
        final GpsController controller = new GpsController(port);

        controller.poll();

        assertTrue(controller.hasGoodFix());
    }

    @Test
    void givenNoFix_whenCheckingGoodFix_thenFalse() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(GGA_NO_FIX));
        final GpsController controller = new GpsController(port);

        controller.poll();

        assertFalse(controller.hasGoodFix());
    }

    @Test
    void givenFixFromThreeSatellitesWithPoorHdop_whenCheckingGoodFix_thenFixIsReportedButNotGood() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(GGA_THREE_SATELLITES_POOR_HDOP));
        final GpsController controller = new GpsController(port);

        controller.poll();

        assertTrue(controller.hasFix());
        assertFalse(controller.hasGoodFix());
    }

    @Test
    void givenHdopAboveLimit_whenCheckingGoodFix_thenFalseEvenWithEnoughSatellites() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(GGA_FIVE_SATELLITES_HDOP_5_5));
        final GpsController controller = new GpsController(port);

        controller.poll();

        assertFalse(controller.hasGoodFix());
    }

    @Test
    void givenExactlyTheMinimumSatellitesAndMaximumHdop_whenCheckingGoodFix_thenTrue() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(GGA_FOUR_SATELLITES_HDOP_5_0));
        final GpsController controller = new GpsController(port);

        controller.poll();

        assertTrue(controller.hasGoodFix());
    }

    @Test
    void givenMixOfFixes_whenPolling_thenStatisticsCoverTheWholeRun() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(GGA_NO_FIX) + crlf(GGA_THREE_SATELLITES_POOR_HDOP) + crlf(GGA_FIX) + crlf(GGA_FIVE_SATELLITES_HDOP_5_5)
                + crlf(RMC_FIX.replace("4807.038", "4807.039")));
        final GpsController controller = new GpsController(port);

        controller.poll();

        assertEquals(4, controller.getGgaCount());
        assertEquals(0.25, controller.getGoodFixFraction(), 1e-9);
        assertEquals(0.9, controller.getBestHdop(), 1e-9);
        assertEquals(4, controller.getAcceptedLineCount());
        assertEquals(1, controller.getRejectedLineCount());
        assertEquals(0.2, controller.getRejectedLineFraction(), 1e-9);
    }

    @Test
    void givenNothingRead_whenReadingStatistics_thenZeroAndNoBestHdop() {
        final GpsController controller = new GpsController(new FakeGpsPort());

        assertEquals(0.0, controller.getGoodFixFraction(), 1e-9);
        assertEquals(0.0, controller.getRejectedLineFraction(), 1e-9);
        assertTrue(Double.isNaN(controller.getBestHdop()));
    }

    @Test
    void givenSentencesWaiting_whenReadingLines_thenReturnsThemOneAtATime() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(RMC_FIX) + crlf(GGA_FIX));
        final GpsController controller = new GpsController(port);

        assertEquals(RMC_FIX, controller.readLine().get());
        assertEquals(GGA_FIX, controller.readLine().get());
        assertFalse(controller.readLine().isPresent());
    }

    @Test
    void givenSentenceWaiting_whenReadingComponents_thenReturnsFields() {
        final FakeGpsPort port = new FakeGpsPort();
        port.load(crlf(VTG));
        final GpsController controller = new GpsController(port);

        final String[] components = controller.readComponents();

        assertEquals("GNVTG", components[0]);
        assertEquals("N", components[components.length - 1]);
    }

    @Test
    void givenNothingWaiting_whenReadingComponents_thenReturnsEmptyArray() {
        assertEquals(0, new GpsController(new FakeGpsPort()).readComponents().length);
    }
}
