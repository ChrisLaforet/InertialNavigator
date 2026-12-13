package com.chrislaforetsoftware.control;

import com.chrislaforetsoftware.device.Gps;
import com.chrislaforetsoftware.device.GpsPort;
import com.chrislaforetsoftware.device.I2CBuilder;
import com.chrislaforetsoftware.device.I2CSupport;
import com.chrislaforetsoftware.device.nmea.GgaSentence;
import com.chrislaforetsoftware.device.nmea.NmeaLineAssembler;
import com.chrislaforetsoftware.device.nmea.NmeaParser;
import com.chrislaforetsoftware.device.nmea.RmcSentence;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

// Read about DDC in https://ozzmaker.com/wp-content/uploads/2019/09/u-blox8-M8_ReceiverDescrProtSpec_UBX-13003221_Public.pdf
//
//$GPVTG	Vector track and Speed over the Ground
//$GPGGA	GGA - essential fix data which provide 3D location and accuracy data.
//$GPGLL	GLL - Geographic Latitude and Longitude
//$GPGSA	GSA - details on the nature of the fix. It includes the numbers of the satellites
//$GPGSV	Detailed satelite data
//$GPRMC	RMC - The recommended minimum
//
// The receiver fills a buffer with NMEA text.  Each poll reads how many bytes are waiting, reads that many
// (in pieces of at most MAXIMUM_READ_BYTES), and feeds them to an assembler that returns whole lines.  Lines
// with a bad checksum (the I2C clock stretching bug) are dropped.  An I/O error just skips that poll.

public class GpsController implements IController {

    public static final int MAXIMUM_READ_BYTES = 255;
    public static final int MAXIMUM_READS_PER_POLL = 8;

    private Gps gps;
    private GpsPort gpsPort;
    private NmeaLineAssembler assembler = new NmeaLineAssembler();
    private Deque<String> pendingLines = new ArrayDeque<>();
    private Optional<RmcSentence> latestRmc = Optional.empty();
    private Optional<GgaSentence> latestGga = Optional.empty();
    private int errorCount = 0;
    private int rejectedLineCount = 0;

    public GpsController(Gps gps) {
        this.gps = gps;
        this.gpsPort = gps;
    }

    public GpsController(GpsPort gpsPort) {
        this.gpsPort = gpsPort;
    }

    public I2CBuilder getI2CBuilder() {
        return gps;
    }

    /**
     * Reads whatever the receiver has waiting and returns the valid NMEA sentences found (without line endings).
     * Also remembers the latest RMC and GGA sentences.  Returns an empty list when nothing is waiting or the
     * read failed.
     */
    public List<String> poll() {
        final List<String> validLines = new ArrayList<>();
        try {
            for (int reads = 0; reads < MAXIMUM_READS_PER_POLL; reads++) {
                final int available = gpsPort.readBytesAvailable();
                if (available <= 0) {
                    break;
                }
                final byte[] bytes = gpsPort.readStream(Math.min(available, MAXIMUM_READ_BYTES));
                for (String line : assembler.add(bytes)) {
                    final Optional<String> validated = I2CSupport.validateNMEALine(line);
                    if (validated.isPresent()) {
                        validLines.add(validated.get());
                        remember(validated.get());
                    } else {
                        rejectedLineCount++;
                    }
                }
            }
        } catch (RuntimeException e) {
            // a failed read can leave half a sentence behind; start the next one cleanly
            errorCount++;
            assembler.reset();
        }
        return validLines;
    }

    /**
     * Returns the next valid sentence, polling the receiver if none is waiting.
     */
    public Optional<String> readLine() {
        if (pendingLines.isEmpty()) {
            pendingLines.addAll(poll());
        }
        return Optional.ofNullable(pendingLines.pollFirst());
    }

    public String[] readComponents() {
        final Optional<String> line = readLine();
        if (line.isPresent()) {
            return I2CSupport.extractGPSComponents(line.get());
        }
        return new String[0];
    }

    public Optional<RmcSentence> getLatestRmc() {
        return latestRmc;
    }

    public Optional<GgaSentence> getLatestGga() {
        return latestGga;
    }

    /** True when the latest GGA sentence reports a fix. */
    public boolean hasFix() {
        return latestGga.isPresent() && latestGga.get().hasFix();
    }

    /** The number of polls that failed with an I/O error. */
    public int getErrorCount() {
        return errorCount;
    }

    /** The number of lines dropped for a bad checksum or format. */
    public int getRejectedLineCount() {
        return rejectedLineCount;
    }

    private void remember(String sentence) {
        final Optional<RmcSentence> rmc = NmeaParser.parseRmc(sentence);
        if (rmc.isPresent()) {
            latestRmc = rmc;
            return;
        }
        final Optional<GgaSentence> gga = NmeaParser.parseGga(sentence);
        if (gga.isPresent()) {
            latestGga = gga;
        }
    }
}
