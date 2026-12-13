package com.chrislaforetsoftware.control;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class GpsControllerTest {

    private static final String RMC_NO_FIX = "$GNRMC,020232.00,V,,,,,,,081226,,,N*6D";
    private static final String GGA_NO_FIX = "$GNGGA,020232.00,,,,,0,03,4.65,,,,,,*4D";
    private static final String VTG = "$GNVTG,,,,,,,,,N*2E";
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
    void givenIoErrorMidSentence_whenPolling_thenPartialSentenceIsDiscarded() {
        final FakeGpsPort port = new FakeGpsPort();
        final GpsController controller = new GpsController(port);
        port.load(VTG.substring(0, 10));
        controller.poll();                  // half a sentence is now held
        port.failNextReads(1);
        controller.poll();                  // error: the held half is dropped

        port.load(VTG.substring(10) + "\r\n" + crlf(VTG));
        final List<String> lines = controller.poll();

        assertEquals(1, lines.size());
        assertEquals(VTG, lines.get(0));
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
