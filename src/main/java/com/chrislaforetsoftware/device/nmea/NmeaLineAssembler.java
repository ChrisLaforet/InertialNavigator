package com.chrislaforetsoftware.device.nmea;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the stream of bytes read from the GPS (in chunks of any size) into complete NMEA lines.
 * <p>
 * A chunk can end in the middle of a sentence, so the unfinished part is kept until the next chunk.
 * Bytes that are not part of a sentence (the 0xff filler the receiver sends when it has nothing to say,
 * or binary UBX replies) are dropped.  The lines returned have no line ending; they are not checked
 * for a valid checksum (see I2CSupport.validateNMEALine).
 */
public class NmeaLineAssembler {

    public static final int MAXIMUM_LINE_LENGTH = 128;     // a sentence is at most 82 characters

    private static final int NOTHING_TO_READ = 0xff;

    private StringBuilder line = new StringBuilder();

    public List<String> add(byte[] bytes) {
        return add(bytes, bytes.length);
    }

    public List<String> add(byte[] bytes, int length) {
        final List<String> completed = new ArrayList<>();

        for (int offset = 0; offset < length; offset++) {
            final int value = bytes[offset] & 0xff;

            if (value == NOTHING_TO_READ) {
                continue;
            }

            if (value == '$') {
                // a new sentence always starts here, so anything unfinished before it was damaged
                line.setLength(0);
                line.append('$');
            } else if (line.length() == 0) {
                continue;       // not inside a sentence
            } else if (value == '\n') {
                completed.add(stripTrailingCarriageReturn(line.toString()));
                line.setLength(0);
            } else {
                line.append((char)value);
                if (line.length() > MAXIMUM_LINE_LENGTH) {
                    line.setLength(0);      // runaway, wait for the next $
                }
            }
        }
        return completed;
    }

    public void reset() {
        line.setLength(0);
    }

    private static String stripTrailingCarriageReturn(String value) {
        if (value.endsWith("\r")) {
            return value.substring(0, value.length() - 1);
        }
        return value;
    }
}
