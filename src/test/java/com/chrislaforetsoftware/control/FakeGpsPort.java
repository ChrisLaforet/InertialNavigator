package com.chrislaforetsoftware.control;

import com.chrislaforetsoftware.device.GpsPort;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/**
 * A receiver with a byte buffer, like the real one: the count is what is waiting, reading removes bytes.
 */
class FakeGpsPort implements GpsPort {

    private final Deque<Byte> buffer = new ArrayDeque<>();
    private int failuresToThrow = 0;
    private int readStreamCalls = 0;

    void load(String text) {
        for (byte value : text.getBytes(StandardCharsets.ISO_8859_1)) {
            buffer.addLast(value);
        }
    }

    void failNextReads(int count) {
        failuresToThrow = count;
    }

    int getReadStreamCalls() {
        return readStreamCalls;
    }

    @Override
    public int readBytesAvailable() {
        if (failuresToThrow > 0) {
            failuresToThrow--;
            throw new RuntimeException("Remote I/O error");
        }
        return buffer.size();
    }

    @Override
    public byte[] readStream(int count) {
        readStreamCalls++;
        final byte[] values = new byte[count];
        Arrays.fill(values, (byte)0xff);        // filler when nothing is waiting
        for (int offset = 0; offset < count && !buffer.isEmpty(); offset++) {
            values[offset] = buffer.removeFirst();
        }
        return values;
    }
}
