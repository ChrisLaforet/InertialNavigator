package com.chrislaforetsoftware.in;


import com.chrislaforetsoftware.calibration.MagnetometerCalibration;
import com.chrislaforetsoftware.control.GpsController;
import com.chrislaforetsoftware.control.MagnetometerController;
import com.chrislaforetsoftware.device.Gps;
import com.chrislaforetsoftware.device.GyroAccelerometer;
import com.chrislaforetsoftware.device.Magnetometer;
import com.chrislaforetsoftware.device.PressureSensor;
import com.chrislaforetsoftware.device.nmea.GgaSentence;
import com.chrislaforetsoftware.device.nmea.RmcSentence;
import com.chrislaforetsoftware.math.Vector3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class InertialNavigator {

    public static final int GYRO_ACCELEROMETER_ADDRESS = 0x6a;
    public static final int MAGNETOMETER_ADDRESS = 0x1c;
    public static final int PRESSURE_SENSOR_ADDRESS = 0x77;
    public static final int GPS_ADDRESS = 0x42;

    public static final int GPS_POLL_COUNT = 150;
    public static final long GPS_POLL_INTERVAL_MILLISECONDS = 200;

    public static final String CALIBRATE_MAGNETOMETER_ARGUMENT = "calibrate-mag";
    public static final Path MAGNETOMETER_CALIBRATION_FILE = Paths.get("magnetometer-calibration.properties");
    public static final Path MAGNETOMETER_SAMPLES_FILE = Paths.get("magnetometer-samples.csv");
    public static final long MAGNETOMETER_CALIBRATION_MILLISECONDS = 30000;

    public static final int BUS_CONTROLLER_ZERO = 0;
    public static final int BUS_CONTROLLER_ONE = 1;

    public static void main(String [] args) {
        //System.out.println("Hello World");

        // TODO: Permit selection of the BUS in args

        if (args.length > 0 && CALIBRATE_MAGNETOMETER_ARGUMENT.equals(args[0])) {
            calibrateMagnetometer(new Magnetometer(BUS_CONTROLLER_ONE, MAGNETOMETER_ADDRESS));
            return;
        }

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
        System.out.println("Magnetometer present: " + magnetometerController.isPresent());
        magnetometer.sleepFor(300);        // the first reading at 5 Hz takes up to 200 ms, so status and temperature wait for it too
        System.out.println("Magnetometer status: " + magnetometerController.getStatus());
        System.out.println("Magnetometer temp (raw, 8 per degree C): " + magnetometerController.getTemperature());
        final Vector3 field = magnetometerController.readFieldGauss();
        System.out.println("Magnetometer field (gauss, uncalibrated): " + field + " magnitude=" + field.norm());
        if (Files.exists(MAGNETOMETER_CALIBRATION_FILE)) {
            try {
                final Vector3 corrected = MagnetometerCalibration.load(MAGNETOMETER_CALIBRATION_FILE).apply(field);
                System.out.println("Magnetometer field (gauss, calibrated): " + corrected + " magnitude=" + corrected.norm());
            } catch (IOException e) {
                System.out.println("Could not read " + MAGNETOMETER_CALIBRATION_FILE + ": " + e.getMessage());
            }
        }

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

    /**
     * Collects magnetometer readings for 30 seconds while the board is turned through every orientation, then
     * works out the hard iron offset and soft iron scale and saves them.  Keep the board away from the router,
     * battery and cables while doing this, and mount it as it will be used.
     */
    private static void calibrateMagnetometer(Magnetometer magnetometer) {
        final MagnetometerController controller = new MagnetometerController(magnetometer);
        if (!controller.isPresent()) {
            System.out.println("The magnetometer did not answer with the expected WHO_AM_I value.");
            return;
        }
        controller.enableMediumPowerAndSensitivity();       // 20 readings a second

        System.out.println("Turn the board slowly through every orientation (figure eights, then flip it over)"
                + " for " + (MAGNETOMETER_CALIBRATION_MILLISECONDS / 1000) + " seconds.  Starting now.");

        final List<Vector3> samples = new ArrayList<>();
        int saturated = 0;
        final long end = System.nanoTime() + MAGNETOMETER_CALIBRATION_MILLISECONDS * 1000000L;
        while (System.nanoTime() < end) {
            try {
                if (controller.isDataReady()) {
                    final int[] counts = controller.readRawCounts();
                    if (MagnetometerController.isSaturated(counts)) {
                        saturated++;
                    } else {
                        samples.add(controller.toGauss(counts));
                    }
                }
            } catch (RuntimeException e) {
                // an occasional bus error just costs one reading
            }
            magnetometer.sleepFor(10);
        }
        System.out.println("Collected " + samples.size() + " readings (" + saturated + " out of range, dropped).");

        try {
            final List<String> lines = new ArrayList<>();
            lines.add("x,y,z");
            for (Vector3 sample : samples) {
                lines.add(sample.getX() + "," + sample.getY() + "," + sample.getZ());
            }
            Files.write(MAGNETOMETER_SAMPLES_FILE, lines);
            System.out.println("Raw readings saved to " + MAGNETOMETER_SAMPLES_FILE + " for plotting.");
        } catch (IOException e) {
            System.out.println("Could not save the readings: " + e.getMessage());
        }

        final Optional<MagnetometerCalibration> calibration = MagnetometerCalibration.fromSamples(samples);
        if (calibration.isEmpty()) {
            System.out.println("Not enough variation to calibrate: turn the board through all three axes and try again.");
            return;
        }

        System.out.println("Hard iron offset (gauss): " + calibration.get().getOffset());
        System.out.println("Soft iron scale: " + calibration.get().getScale());
        System.out.println("Spread of the field magnitude: before " + String.format("%.1f%%", MagnetometerCalibration.IDENTITY.spread(samples) * 100)
                + ", after " + String.format("%.1f%%", calibration.get().spread(samples) * 100)
                + " (the local Earth field is roughly 0.25 to 0.65 gauss)");
        try {
            calibration.get().save(MAGNETOMETER_CALIBRATION_FILE);
            System.out.println("Saved to " + MAGNETOMETER_CALIBRATION_FILE);
        } catch (IOException e) {
            System.out.println("Could not save the calibration: " + e.getMessage());
        }
    }
}
