package com.chrislaforetsoftware.in;


import com.chrislaforetsoftware.calibration.AccelerometerCalibration;
import com.chrislaforetsoftware.calibration.GyroCalibration;
import com.chrislaforetsoftware.calibration.MagnetometerCalibration;
import com.chrislaforetsoftware.calibration.StillnessDetector;
import com.chrislaforetsoftware.control.AccelerometerController;
import com.chrislaforetsoftware.control.GpsController;
import com.chrislaforetsoftware.control.MagnetometerController;
import com.chrislaforetsoftware.control.PressureSensorController;
import com.chrislaforetsoftware.device.Gps;
import com.chrislaforetsoftware.device.GyroAccelerometer;
import com.chrislaforetsoftware.device.I2CBuilder;
import com.chrislaforetsoftware.device.ImuSample;
import com.chrislaforetsoftware.device.Magnetometer;
import com.chrislaforetsoftware.device.PressureSensor;
import com.chrislaforetsoftware.device.nmea.GgaSentence;
import com.chrislaforetsoftware.device.nmea.RmcSentence;
import com.chrislaforetsoftware.math.Barometry;
import com.chrislaforetsoftware.math.Vector3;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class InertialNavigator {

    public static final int GYRO_ACCELEROMETER_ADDRESS = 0x6a;
    public static final int MAGNETOMETER_ADDRESS = 0x1c;
    public static final int PRESSURE_SENSOR_ADDRESS = 0x77;
    private static final int PRESSURE_FIRST_READING_MILLISECONDS = 200;
    public static final int GPS_ADDRESS = 0x42;

    public static final int GPS_POLL_COUNT = 150;
    public static final long GPS_POLL_INTERVAL_MILLISECONDS = 200;

    public static final String CALIBRATE_MAGNETOMETER_ARGUMENT = "calibrate-mag";
    public static final Path MAGNETOMETER_CALIBRATION_FILE = Paths.get("magnetometer-calibration.properties");
    public static final Path MAGNETOMETER_SAMPLES_FILE = Paths.get("magnetometer-samples.csv");
    public static final long MAGNETOMETER_CALIBRATION_MILLISECONDS = 30000;

    public static final String CALIBRATE_IMU_ARGUMENT = "calibrate-imu";
    public static final Path GYRO_CALIBRATION_FILE = Paths.get("gyro-calibration.properties");
    public static final Path ACCELEROMETER_CALIBRATION_FILE = Paths.get("accelerometer-calibration.properties");
    public static final long IMU_READOUT_MILLISECONDS = 1000;
    public static final long GYRO_CALIBRATION_MILLISECONDS = 5000;
    public static final long POSE_CAPTURE_MILLISECONDS = 1500;
    public static final int POSE_AVERAGE_SAMPLES = 100;

    public static final int BUS_CONTROLLER_ZERO = 0;
    public static final int BUS_CONTROLLER_ONE = 1;

    public static void main(String [] args) {
        //System.out.println("Hello World");

        // TODO: Permit selection of the BUS in args

        if (args.length > 0 && CALIBRATE_MAGNETOMETER_ARGUMENT.equals(args[0])) {
            calibrateMagnetometer(new Magnetometer(BUS_CONTROLLER_ONE, MAGNETOMETER_ADDRESS));
            return;
        }

        if (args.length > 0 && CALIBRATE_IMU_ARGUMENT.equals(args[0])) {
            calibrateImu(new GyroAccelerometer(BUS_CONTROLLER_ONE, GYRO_ACCELEROMETER_ADDRESS));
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

        showImu(new AccelerometerController(accelerometer));
        showPressure(new PressureSensorController(pressureSensor));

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

    /**
     * Prints the barometer's temperature and pressure, and the height that pressure works out to when measured
     * from standard sea level (the weather moves this by tens of meters, so only changes in it mean anything).
     */
    private static void showPressure(PressureSensorController controller) {
        System.out.println("Barometer present: " + controller.isPresent());
        if (!controller.isPresent()) {
            return;
        }
        controller.getI2CBuilder().sleepFor(PRESSURE_FIRST_READING_MILLISECONDS);
        System.out.println("Barometer errors: " + controller.hasError() + ", data ready: " + controller.isDataReady());
        final double pascals = controller.readPressurePascals();
        System.out.println("Barometer temperature (C): " + controller.readTemperatureCelsius());
        System.out.println("Barometer pressure (hPa): " + pascals / 100.0);
        System.out.println("Barometer height above standard sea level (m): "
                + Barometry.altitudeMeters(pascals, Barometry.STANDARD_SEA_LEVEL_PASCALS));
    }

    /**
     * Reads the gyroscope and accelerometer for a second and prints the last reading, with the saved calibrations
     * applied when they exist, and whether the board looked still.
     */
    private static void showImu(AccelerometerController controller) {
        System.out.println("IMU present: " + controller.isPresent());
        final List<ImuSample> samples = collectSamples(controller, IMU_READOUT_MILLISECONDS);
        if (samples.isEmpty()) {
            System.out.println("IMU: no readings came back.");
            diagnoseImu(controller);
            return;
        }

        final StillnessDetector stillness = new StillnessDetector();
        for (ImuSample sample : samples) {
            stillness.add(sample);
        }
        final ImuSample last = samples.get(samples.size() - 1);
        System.out.println("IMU readings in one second: " + samples.size());
        System.out.println("IMU acceleration (g, uncalibrated): " + last.getAcceleration() + " magnitude=" + last.getAcceleration().norm());
        System.out.println("IMU angular rate (deg/s, uncalibrated): " + last.getAngularRate());

        try {
            if (Files.exists(ACCELEROMETER_CALIBRATION_FILE)) {
                final Vector3 corrected = AccelerometerCalibration.load(ACCELEROMETER_CALIBRATION_FILE).apply(last.getAcceleration());
                System.out.println("IMU acceleration (g, calibrated): " + corrected + " magnitude=" + corrected.norm());
            }
            if (Files.exists(GYRO_CALIBRATION_FILE)) {
                System.out.println("IMU angular rate (deg/s, calibrated): "
                        + GyroCalibration.load(GYRO_CALIBRATION_FILE).apply(last.getAngularRate()));
            }
        } catch (IOException e) {
            System.out.println("Could not read an IMU calibration file: " + e.getMessage());
        }
        System.out.println("IMU board still: " + stillness.isStill());
    }

    /**
     * Prints what the IMU registers hold, which status flags show up, and the error (if any) from a direct read, so
     * that a silent failure to produce readings can be told apart: not switched on, not reporting data, or bus errors.
     */
    private static void diagnoseImu(AccelerometerController controller) {
        final I2CBuilder device = controller.getI2CBuilder();
        System.out.println("IMU diagnostics (when working: CTRL1_XL=0x48, CTRL2_G=0x44, CTRL3_C=0x44, STATUS includes 0x03):");
        System.out.println("  CTRL1_XL (accelerometer) = " + describeRegister(device, GyroAccelerometer.LSM6DSL_CTRL1_XL));
        System.out.println("  CTRL2_G (gyroscope)      = " + describeRegister(device, GyroAccelerometer.LSM6DSL_CTRL2_G));
        System.out.println("  CTRL3_C                  = " + describeRegister(device, GyroAccelerometer.LSM6DSL_CTRL3_C));

        final java.util.Set<String> statuses = new java.util.TreeSet<>();
        for (int poll = 0; poll < 50; poll++) {
            statuses.add(describeRegister(device, GyroAccelerometer.LSM6DSL_STATUS_REG));
            device.sleepFor(5);
        }
        System.out.println("  STATUS values seen in 250 ms: " + statuses);

        try {
            final ImuSample sample = controller.readSample();
            System.out.println("  A direct read worked: acceleration " + sample.getAcceleration()
                    + " g, angular rate " + sample.getAngularRate() + " deg/s");
        } catch (RuntimeException e) {
            System.out.println("  A direct read failed: " + e);
        }
    }

    private static String describeRegister(I2CBuilder device, int register) {
        try {
            return String.format("0x%02x", device.readByteFrom(register) & 0xff);
        } catch (RuntimeException e) {
            return "error (" + e.getMessage() + ")";
        }
    }

    /**
     * Collects readings for the given time.  A bus error only costs the one reading.
     */
    private static List<ImuSample> collectSamples(AccelerometerController controller, long milliseconds) {
        final List<ImuSample> samples = new ArrayList<>();
        final long end = System.nanoTime() + milliseconds * 1000000L;
        while (System.nanoTime() < end) {
            try {
                if (controller.isSampleReady()) {
                    samples.add(controller.readSample());
                }
            } catch (RuntimeException e) {
                // an occasional bus error just costs one reading
            }
            controller.getI2CBuilder().sleepFor(2);
        }
        return samples;
    }

    /**
     * Step 1 finds the gyroscope's bias with the board still.  Step 2 rests the board in each of six positions, and
     * works out the accelerometer's offsets and gains from gravity.  Each position is recognised from the readings, so
     * there is no need to know which way the axes point: the program says what it found.
     */
    private static void calibrateImu(GyroAccelerometer device) {
        final AccelerometerController controller = new AccelerometerController(device);
        if (!controller.isPresent()) {
            System.out.println("The gyroscope and accelerometer did not answer with the expected WHO_AM_I value.");
            return;
        }

        final BufferedReader input = new BufferedReader(new InputStreamReader(System.in));
        try {
            System.out.println("Step 1 of 2: gyroscope.  Put the board on a steady surface and do not touch it or the table.");
            System.out.println("Press Enter to start; keep it still for " + (GYRO_CALIBRATION_MILLISECONDS / 1000) + " seconds.");
            if (input.readLine() == null) {
                return;
            }
            calibrateGyro(controller);

            System.out.println();
            System.out.println("Step 2 of 2: accelerometer.  The board will be rested on six different faces, one at a time.");
            calibrateAccelerometer(controller, input);
        } catch (IOException e) {
            System.out.println("Could not read from the keyboard: " + e.getMessage());
        }
    }

    private static void calibrateGyro(AccelerometerController controller) {
        final List<Vector3> rates = new ArrayList<>();
        for (ImuSample sample : collectSamples(controller, GYRO_CALIBRATION_MILLISECONDS)) {
            rates.add(sample.getAngularRate());
        }
        System.out.println("Collected " + rates.size() + " gyroscope readings.");

        final Optional<GyroCalibration> calibration = GyroCalibration.fromSamples(rates);
        if (calibration.isEmpty()) {
            System.out.println("The board moved, or too few readings came back: try again with the board perfectly still.");
            return;
        }

        System.out.println("Gyroscope bias (deg/s): " + calibration.get().getBias() + "  (the datasheet allows up to +/-3)");
        System.out.println("Gyroscope noise at rest (deg/s): " + calibration.get().getNoise());
        try {
            calibration.get().save(GYRO_CALIBRATION_FILE);
            System.out.println("Saved to " + GYRO_CALIBRATION_FILE);
        } catch (IOException e) {
            System.out.println("Could not save the calibration: " + e.getMessage());
        }
    }

    private static void calibrateAccelerometer(AccelerometerController controller, BufferedReader input) throws IOException {
        final Map<AccelerometerCalibration.Pose, Vector3> readings = new EnumMap<>(AccelerometerCalibration.Pose.class);

        while (readings.size() < AccelerometerCalibration.Pose.values().length) {
            final List<AccelerometerCalibration.Pose> missing = new ArrayList<>();
            for (AccelerometerCalibration.Pose pose : AccelerometerCalibration.Pose.values()) {
                if (!readings.containsKey(pose)) {
                    missing.add(pose);
                }
            }
            System.out.println("Still needed: " + missing + "  (for example PlusZUp means the Z axis points at the ceiling).");
            System.out.println("Rest the board on a different face so that one axis points straight up or down, let go of it,");
            System.out.println("then press Enter (or type q and press Enter to stop).");
            final String answer = input.readLine();
            if (answer == null || answer.trim().equalsIgnoreCase("q")) {
                break;
            }

            final Vector3 average = averageStillAcceleration(controller);
            if (average == null) {
                System.out.println("The board was not still.  Put it down and keep clear of it, then try again.");
                continue;
            }
            final Optional<AccelerometerCalibration.Pose> pose = AccelerometerCalibration.classify(average);
            if (pose.isEmpty()) {
                System.out.println("That was not square to an axis (reading " + average + " g).  Use a flat face.");
                continue;
            }
            final boolean repeated = readings.containsKey(pose.get());
            readings.put(pose.get(), average);
            System.out.println("Recorded " + pose.get() + ": " + average + " g" + (repeated ? " (replacing the earlier one)" : ""));
        }

        final Optional<AccelerometerCalibration> calibration = AccelerometerCalibration.fromPoses(readings);
        if (calibration.isEmpty()) {
            System.out.println("Not all six positions were recorded, so the accelerometer was not calibrated.");
            return;
        }

        System.out.println("Accelerometer offset (g): " + calibration.get().getOffset() + "  (the datasheet allows up to +/-0.04)");
        System.out.println("Accelerometer scale: " + calibration.get().getScale());
        try {
            calibration.get().save(ACCELEROMETER_CALIBRATION_FILE);
            System.out.println("Saved to " + ACCELEROMETER_CALIBRATION_FILE);
        } catch (IOException e) {
            System.out.println("Could not save the calibration: " + e.getMessage());
        }
    }

    /**
     * Returns the average acceleration over the last part of a short recording, or null if the board was not still at
     * the end of it.
     */
    private static Vector3 averageStillAcceleration(AccelerometerController controller) {
        final List<ImuSample> samples = collectSamples(controller, POSE_CAPTURE_MILLISECONDS);
        final StillnessDetector stillness = new StillnessDetector();
        for (ImuSample sample : samples) {
            stillness.add(sample);
        }
        if (!stillness.isStill()) {
            return null;
        }

        final List<Vector3> accelerations = new ArrayList<>();
        for (ImuSample sample : samples.subList(Math.max(0, samples.size() - POSE_AVERAGE_SAMPLES), samples.size())) {
            accelerations.add(sample.getAcceleration());
        }
        Vector3 sum = Vector3.ZERO;
        for (Vector3 acceleration : accelerations) {
            sum = sum.plus(acceleration);
        }
        return sum.times(1.0 / accelerations.size());
    }
}
