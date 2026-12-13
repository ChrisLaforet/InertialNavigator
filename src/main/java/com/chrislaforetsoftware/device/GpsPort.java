package com.chrislaforetsoftware.device;

/**
 * What the GPS controller needs from the receiver: how many bytes are waiting, and a way to read them.
 */
public interface GpsPort {

    /** The number of bytes the receiver has waiting in its output buffer. */
    int readBytesAvailable();

    /** Reads count bytes from the receiver's data stream. */
    byte[] readStream(int count);
}
