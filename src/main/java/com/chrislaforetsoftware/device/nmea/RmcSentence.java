package com.chrislaforetsoftware.device.nmea;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * RMC - recommended minimum navigation data: time, date, position, speed and course over the ground.
 * Latitude and longitude are decimal degrees (north and east positive).
 */
public class RmcSentence {

    public static final double METERS_PER_NAUTICAL_MILE = 1852.0;
    public static final double SECONDS_PER_HOUR = 3600.0;

    private boolean valid;
    private Optional<LocalTime> time;
    private Optional<LocalDate> date;
    private OptionalDouble latitude;
    private OptionalDouble longitude;
    private OptionalDouble speedKnots;
    private OptionalDouble courseDegrees;

    public RmcSentence(boolean valid, Optional<LocalTime> time, Optional<LocalDate> date,
                       OptionalDouble latitude, OptionalDouble longitude,
                       OptionalDouble speedKnots, OptionalDouble courseDegrees) {
        this.valid = valid;
        this.time = time;
        this.date = date;
        this.latitude = latitude;
        this.longitude = longitude;
        this.speedKnots = speedKnots;
        this.courseDegrees = courseDegrees;
    }

    /** True when the receiver reports a valid fix (status A); false means no fix (status V). */
    public boolean isValid() {
        return valid;
    }

    public Optional<LocalTime> getTime() {
        return time;
    }

    public Optional<LocalDate> getDate() {
        return date;
    }

    public OptionalDouble getLatitude() {
        return latitude;
    }

    public OptionalDouble getLongitude() {
        return longitude;
    }

    public OptionalDouble getSpeedKnots() {
        return speedKnots;
    }

    public OptionalDouble getSpeedMetersPerSecond() {
        if (speedKnots.isPresent()) {
            return OptionalDouble.of(speedKnots.getAsDouble() * METERS_PER_NAUTICAL_MILE / SECONDS_PER_HOUR);
        }
        return OptionalDouble.empty();
    }

    /** Course over the ground in degrees true. */
    public OptionalDouble getCourseDegrees() {
        return courseDegrees;
    }
}
