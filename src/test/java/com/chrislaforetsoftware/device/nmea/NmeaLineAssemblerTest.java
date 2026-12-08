package com.chrislaforetsoftware.device.nmea;

import com.chrislaforetsoftware.device.I2CSupport;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NmeaLineAssemblerTest {

    private static final String VTG = "$GNVTG,,,,,,,,,N*2E";
    private static final String GLL = "$GNGLL,,,,,020232.00,V,N*55";

    private static byte[] bytesOf(String value) {
        return value.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    void givenCompleteLine_whenAdding_thenReturnsLineWithoutLineEnding() {
        final NmeaLineAssembler assembler = new NmeaLineAssembler();

        final List<String> lines = assembler.add(bytesOf(VTG + "\r\n"));

        assertEquals(1, lines.size());
        assertEquals(VTG, lines.get(0));
    }

    @Test
    void givenLineEndingWithLineFeedOnly_whenAdding_thenReturnsLine() {
        final NmeaLineAssembler assembler = new NmeaLineAssembler();

        final List<String> lines = assembler.add(bytesOf(VTG + "\n"));

        assertEquals(1, lines.size());
        assertEquals(VTG, lines.get(0));
    }

    @Test
    void givenTwoLinesInOneChunk_whenAdding_thenReturnsBothInOrder() {
        final NmeaLineAssembler assembler = new NmeaLineAssembler();

        final List<String> lines = assembler.add(bytesOf(VTG + "\r\n" + GLL + "\r\n"));

        assertEquals(Arrays.asList(VTG, GLL), lines);
    }

    @Test
    void givenLineSplitAcrossChunks_whenAdding_thenReturnsLineOnceComplete() {
        final NmeaLineAssembler assembler = new NmeaLineAssembler();

        final List<String> first = assembler.add(bytesOf("$GNVTG,,,,,"));
        final List<String> second = assembler.add(bytesOf(",,,,N*2E\r"));
        final List<String> third = assembler.add(bytesOf("\n"));

        assertTrue(first.isEmpty());
        assertTrue(second.isEmpty());
        assertEquals(Arrays.asList(VTG), third);
    }

    @Test
    void givenFillerBytes_whenAdding_thenTheyAreIgnored() {
        final NmeaLineAssembler assembler = new NmeaLineAssembler();
        final byte[] chunk = bytesOf("\u00ff\u00ff\u00ff" + "$GNVTG,,,,\u00ff\u00ff,,,,,N*2E\r\n" + "\u00ff\u00ff");

        final List<String> lines = assembler.add(chunk);

        assertEquals(Arrays.asList(VTG), lines);
    }

    @Test
    void givenBinaryBytesBeforeFirstSentence_whenAdding_thenTheyAreDropped() {
        final NmeaLineAssembler assembler = new NmeaLineAssembler();
        // start of a UBX reply: b5 62 06 00 ...
        final byte[] chunk = bytesOf("\u00b5b\u0006\u0000\u0014\u0000\r\n" + VTG + "\r\n");

        final List<String> lines = assembler.add(chunk);

        assertEquals(Arrays.asList(VTG), lines);
    }

    @Test
    void givenNewDollarSignBeforeLineEnds_whenAdding_thenDamagedPartIsDiscarded() {
        final NmeaLineAssembler assembler = new NmeaLineAssembler();

        final List<String> lines = assembler.add(bytesOf("$GNRM" + VTG + "\r\n"));

        assertEquals(Arrays.asList(VTG), lines);
    }

    @Test
    void givenRunawayLine_whenAdding_thenDiscardedAndNextLineStillRead() {
        final NmeaLineAssembler assembler = new NmeaLineAssembler();
        final StringBuilder runaway = new StringBuilder("$");
        for (int count = 0; count < 300; count++) {
            runaway.append('A');
        }

        final List<String> lines = assembler.add(bytesOf(runaway + "\r\n" + VTG + "\r\n"));

        assertEquals(Arrays.asList(VTG), lines);
    }

    @Test
    void givenLength_whenAdding_thenOnlyThatManyBytesAreUsed() {
        final NmeaLineAssembler assembler = new NmeaLineAssembler();
        final byte[] buffer = bytesOf(VTG + "\r\n" + GLL + "\r\n");

        final List<String> lines = assembler.add(buffer, VTG.length() + 2);

        assertEquals(Arrays.asList(VTG), lines);
    }

    @Test
    void givenPartialLine_whenReset_thenPartialLineIsForgotten() {
        final NmeaLineAssembler assembler = new NmeaLineAssembler();
        assembler.add(bytesOf("$GNVTG,,,"));

        assembler.reset();
        final List<String> lines = assembler.add(bytesOf(",,,N*2E\r\n"));

        assertTrue(lines.isEmpty());
    }

    @Test
    void givenCapturedStreamInSmallChunks_whenAdding_thenEverySentenceIsRecoveredAndValid() {
        final String[] captured = {
            "$GNRMC,020232.00,V,,,,,,,081226,,,N*6D",
            "$GNVTG,,,,,,,,,N*2E",
            "$GNGGA,020232.00,,,,,0,03,4.65,,,,,,*4D",
            "$GNGSA,A,1,11,06,,,,,,,,,,,4.75,4.65,1.00*18",
            "$GPGSV,2,1,06,04,08,059,07,05,13,205,,06,64,015,24,11,62,288,20*79",
            "$GLGSV,3,3,09,83,36,294,*5D",
            "$GNGLL,,,,,020232.00,V,N*55",
            "$GNTXT,01,01,01,More than 100 frame errors, UART RX was disabled*70"
        };
        final StringBuilder stream = new StringBuilder("\u00ff\u00ff");
        for (String sentence : captured) {
            stream.append(sentence).append("\r\n");
        }
        stream.append("\u00ff\u00ff\u00ff");
        final byte[] bytes = bytesOf(stream.toString());

        final NmeaLineAssembler assembler = new NmeaLineAssembler();
        final List<String> recovered = new ArrayList<>();
        final int chunkSize = 37;
        for (int start = 0; start < bytes.length; start += chunkSize) {
            final int length = Math.min(chunkSize, bytes.length - start);
            recovered.addAll(assembler.add(Arrays.copyOfRange(bytes, start, start + length)));
        }

        assertEquals(Arrays.asList(captured), recovered);
        for (String line : recovered) {
            assertTrue(I2CSupport.validateNMEALine(line).isPresent());
        }
    }
}
