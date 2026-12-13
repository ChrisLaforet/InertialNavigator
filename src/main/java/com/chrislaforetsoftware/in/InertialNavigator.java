package com.chrislaforetsoftware.in;


import com.chrislaforetsoftware.control.GpsController;
import com.chrislaforetsoftware.control.MagnetometerController;
import com.chrislaforetsoftware.device.Gps;
import com.chrislaforetsoftware.device.GyroAccelerometer;
import com.chrislaforetsoftware.device.Magnetometer;
import com.chrislaforetsoftware.device.PressureSensor;
import com.chrislaforetsoftware.device.nmea.GgaSentence;
import com.chrislaforetsoftware.device.nmea.RmcSentence;

import java.util.Optional;

public class InertialNavigator {

    public static final int GYRO_ACCELEROMETER_ADDRESS = 0x6a;
    public static final int MAGNETOMETER_ADDRESS = 0x1c;
    public static final int PRESSURE_SENSOR_ADDRESS = 0x77;
    public static final int GPS_ADDRESS = 0x42;     // not showing on bus yet

    public static final int GPS_POLL_COUNT = 150;
    public static final long GPS_POLL_INTERVAL_MILLISECONDS = 200;

    public static final int BUS_CONTROLLER_ZERO = 0;
    public static final int BUS_CONTROLLER_ONE = 1;

    public static void main(String [] args) {
        //System.out.println("Hello World");

        // TODO: Permit selection of the BUS in args

        final Magnetometer magnetometer = new Magnetometer(BUS_CONTROLLER_ONE, MAGNETOMETER_ADDRESS);
        final GyroAccelerometer accelerometer = new GyroAccelerometer(BUS_CONTROLLER_ONE, GYRO_ACCELEROMETER_ADDRESS);
        final Gps gps = new Gps(BUS_CONTROLLER_ONE, GPS_ADDRESS);
        final PressureSensor pressureSensor = new PressureSensor(BUS_CONTROLLER_ONE, PRESSURE_SENSOR_ADDRESS);

        System.out.println(magnetometer.getDetails());
        System.out.println("\r\n");
        System.out.println(accelerometer.getDetails());
        System.out.println("\r\n");
        System.out.println(gps.getDetails());
        System.out.println("\r\n");
        System.out.println(pressureSensor.getDetails());
        System.out.println("\r\n");

        final MagnetometerController magnetometerController = new MagnetometerController(magnetometer);
        System.out.println("Magnetometer status: " + magnetometerController.getStatus());
        System.out.println("Magnetometer temp: " + magnetometerController.getTemperature());

        final GpsController gpsController = new GpsController(gps);
        Optional<RmcSentence> lastRmc = Optional.empty();
        Optional<GgaSentence> lastGga = Optional.empty();
        for (int count = 0; count < GPS_POLL_COUNT; count++) {
            gpsController.poll();

            // the controller replaces its latest sentence on every new one, so a changed object is a new sentence
            if (gpsController.getLatestRmc().isPresent() && gpsController.getLatestRmc().get() != lastRmc.orElse(null)) {
                lastRmc = gpsController.getLatestRmc();
                final RmcSentence rmc = lastRmc.get();
                System.out.println("GPS RMC valid=" + rmc.isValid() + " time=" + rmc.getTime().orElse(null)
                        + " lat=" + rmc.getLatitude() + " lon=" + rmc.getLongitude()
                        + " speed(m/s)=" + rmc.getSpeedMetersPerSecond() + " course=" + rmc.getCourseDegrees());
            }
            if (gpsController.getLatestGga().isPresent() && gpsController.getLatestGga().get() != lastGga.orElse(null)) {
                lastGga = gpsController.getLatestGga();
                final GgaSentence gga = lastGga.get();
                System.out.println("GPS GGA fix=" + gga.getFixQuality() + " satellites=" + gga.getSatellitesUsed()
                        + " hdop=" + gga.getHorizontalDilution() + " good=" + GpsController.isGoodFix(gga) + " altitude(m)=" + gga.getAltitudeMeters());
            }
            gps.sleepFor(GPS_POLL_INTERVAL_MILLISECONDS);
        }
        System.out.println("GPS summary: good fix " + Math.round(gpsController.getGoodFixFraction() * 100)
                + "% of " + gpsController.getGgaCount() + " GGA sentences, best HDOP=" + gpsController.getBestHdop()
                + ", lines accepted=" + gpsController.getAcceptedLineCount()
                + " rejected=" + gpsController.getRejectedLineCount()
                + " (" + Math.round(gpsController.getRejectedLineFraction() * 100) + "%)"
                + ", I/O errors=" + gpsController.getErrorCount());
    }
}
