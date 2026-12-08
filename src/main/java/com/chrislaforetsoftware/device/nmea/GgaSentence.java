package com.chrislaforetsoftware.device.nmea;

import java.time.LocalTime;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * GGA - essential fix data: position, altitude above mean sea level, fix quality and satellite count.
 * Latitude and longitude are decimal degrees (north and east positive).
 */
public class GgaSentence {

    private Optional<LocalTime> time;
    private OptionalDouble latitude;
    private OptionalDouble longitude;
    private int fixQuality;
    private int satellitesUsed;
    private OptionalDouble horizontalDilution;
    private OptionalDouble altitudeMeters;
    private OptionalDouble geoidSeparationMeters;

    public GgaSentence(Optional<LocalTime> time, OptionalDouble latitude, OptionalDouble longitude,
                       int fixQuality, int satellitesUsed, OptionalDouble horizontalDilution,
                       OptionalDouble altitudeMeters, OptionalDouble geoidSeparationMeters) {
        this.time = time;
        this.latitude = latitude;
        this.longitude = longitude;
        this.fixQuality = fixQuality;
        this.satellitesUsed = satellitesUsed;
        this.horizontalDilution = horizontalDilution;
        this.altitudeMeters = altitudeMeters;
        this.geoidSeparationMeters = geoidSeparationMeters;
    }

    public Optional<LocalTime> getTime() {
        return time;
    }

    public OptionalDouble getLatitude() {
        return latitude;
    }

    public OptionalDouble getLongitude() {
        return longitude;
    }

    /** 0 = no fix, 1 = GPS, 2 = differential GPS, 4 = RTK fixed, 5 = RTK float, and so on. */
    public int getFixQuality() {
        return fixQuality;
    }

    public boolean hasFix() {
        return fixQuality > 0;
    }

    public int getSatellitesUsed() {
        return satellitesUsed;
    }

    public OptionalDouble getHorizontalDilution() {
        return horizontalDilution;
    }

    /** Altitude above mean sea level. */
    public OptionalDouble getAltitudeMeters() {
        return altitudeMeters;
    }

    public OptionalDouble getGeoidSeparationMeters() {
        return geoidSeparationMeters;
    }
}
