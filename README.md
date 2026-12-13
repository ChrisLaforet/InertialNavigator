# InertialNavigator experiment

I have become fascinated with the way aircraft inertial navigation works and am experimenting with the logic and calculations behind it.  This codebase in Java is an attempt to wire together something to explore this logic and to play with calculations.

DISCLAIMER: THIS IS AN EXPERIMENTAL PROJECT AND IS NOT TO BE USED AS-IS FOR ANY REAL-WORLD NAVIGATION APPLICATIONS.  ANY USE OF THIS CODEBASE IS ENTIRELY AT YOUR OWN RISK.

# Testbed

The testbed for this is a Raspberry Pi 4 with 4G RAM and the X001G63URN (BerryGPS-IMU containing a BerryIMU v3 - see https://ozzmaker.com/berrygps-berrygps-imu-quick-start-guide/) from Ozzmaker.com which provides an IMU, GPS, and the 10D0F chip.  This exposes an accelerometer, gyroscope, and a barometric sensor in addition to a GPS receiver (of course).

The initial goals is to use a setup period to determine the motion of the Earth, determining direction, then using the GPS (or a manual entry) to seed the origin location.  The next goal will be to track changes in direction/accelerations and attempt to calculate resulting locations.  The GPS will be used to cross-check the results.  Needless to say, these motions need to be normalized to curvature of the Earth!  Subsequent goals will suggest themselves as the project moves forward.

## The chips

All four are on I2C bus 1 (confirm with `i2cdetect -y 1`):

| Address | Chip | Role | Datasheet |
|---|---|---|---|
| 0x1C | LIS3MDL | magnetometer | docs/lis3mdl.pdf |
| 0x42 | u-blox M8 | GPS (DDC, which is I2C) | docs/u-blox8-M8_ReceiverDescrProtSpec_UBX-13003221_Public.pdf |
| 0x6A | LSM6DSL | gyroscope and accelerometer | docs/lsm6dsl-datasheet.pdf |
| 0x77 | BMP388 | barometric pressure | docs/BMP388-ds001.pdf |

A note on the "motion of the Earth" goal: Earth rate is about 15 degrees per hour (0.004 deg/s).  The LSM6DSL datasheet gives its gyro zero-rate level as +/-3 deg/s, about a thousand times larger, so this part cannot find north from Earth rotation.  Heading is planned from the magnetometer plus the accelerometer's gravity vector, with the gyro covering short-term rotation and the GPS covering long-term drift.

# Setting up the Pi

## Enable I2C and set the bus speed

In `/boot/config.txt` (on Raspberry Pi OS Bookworm and later it is `/boot/firmware/config.txt`):

```
dtparam=i2c_arm=on
dtparam=i2c1=on
dtparam=i2c_arm_baudrate=100000
```

Reboot after changing it.  Check the speed that is really in use (100000 is `0001 86a0`):

```
cat /proc/device-tree/soc/i2c@7e804000/clock-frequency | xxd
```

Why 100 kHz: the GPS has to stretch the I2C clock and the Pi's I2C hardware handles that badly.  On this board at 400 kHz, 117 of 150 GPS polls failed with I/O errors.  At 100 kHz it was 5 of 150.  Corrupted sentences are still possible, which is why every NMEA line is checksummed and bad ones are counted and dropped.

## Java and permissions

Java 11 or later and Maven.  The program opens `/dev/i2c-1`, so run it as root or as a user in the `i2c` group.

# Building

```
cd /shared/InertialNavigator
mvn test            # unit tests, no hardware needed
mvn package         # builds target/InertialNavigator-0.1.jar and copies dependencies to target/libs
```

The unit tests use simulated I2C devices, so `mvn test` also works on a laptop.

# Running

All commands are run from the project directory, as root or an `i2c` group user.  Files the program writes go in the directory you run it from.

## Normal run

```
java -jar target/InertialNavigator-0.1.jar
```

It prints, in order:

1. The details of each device (address, bus).
2. The magnetometer: `present` (should be `true`), `status`, raw `temp`, and the magnetic `field` in gauss with its magnitude.  If `magnetometer-calibration.properties` exists, the calibrated field is printed as well.
3. The gyroscope and accelerometer: `IMU present` (should be `true`), the number of readings in one second, the last acceleration in g and angular rate in degrees per second (calibrated too if the calibration files exist), and `IMU board still`.
4. The barometer: `Barometer present` (should be `true`), `errors` (should be `false`), the temperature in degrees C, the pressure in hPa and the height above standard sea level.
5. About 30 seconds of GPS, one line for each new RMC and GGA sentence:
   * `GPS RMC valid=... lat=... lon=... speed(m/s)=... course=...`
   * `GPS GGA fix=... satellites=... hdop=... good=... altitude(m)=...`
6. A summary line, for example `GPS summary: good fix 40% of 38 GGA sentences, best HDOP=2.02, lines accepted=... rejected=... (x%), I/O errors=...`

How to read the IMU output:

* Resting flat, the acceleration magnitude should be close to 1 g, with nearly all of it on one axis.  Without the calibration it can be off by a few percent (the datasheet allows a zero-g offset of up to 40 mg).
* The angular rate at rest should be near zero.  Readings of a degree or two per second are normal for an uncalibrated gyro (the datasheet allows up to 3 deg/s); `calibrate-imu` removes that.
* `IMU board still: true` means the last second looked like a board standing still (no shaking, no turning, only gravity).  That is the test later used for zero-velocity updates.

How to read the barometer output:

* Pressure at sea level is about 1013 hPa and falls about 1 hPa for every 8.4 m of height.  A reading between about 950 and 1050 hPa is plausible; the weather moves it by up to 30 hPa, so the "height above standard sea level" line will not match your real altitude.  Only changes in it mean anything (carry the board up a flight of stairs and it should rise a few meters).
* The temperature is the chip's own, and sits a few degrees above the room because the Pi next to it is warm.
* `Barometer errors: true` means the chip reported a fatal, command or configuration error.

How to read the GPS output:

* `good=true` means a fix from at least 4 satellites with an HDOP of 5.0 or lower.  Use that, not just `fix=1`: indoors the receiver reports a "valid" fix that can be tens of meters out, and `course` is empty when the speed is too low for a reliable heading.
* The magnetic field magnitude of an uncalibrated sensor next to the Pi, router and battery will be wrong.  The Earth's own field is roughly 0.25 to 0.65 gauss.
* `rejected` lines failed their checksum (the I2C clock stretching problem).  A few percent is tolerable, a large percentage means the bus needs attention.

## Calibrating the magnetometer

```
java -jar target/InertialNavigator-0.1.jar calibrate-mag
```

1. Mount the board **as it will be used**: with the router, battery and cables in their working places.  The nearby metal and currents are what is being calibrated out.
2. Start the command, then for 30 seconds turn the board slowly through every orientation: figure eights, then flip it over and tilt it on its edges.  Covering all three axes matters.
3. It prints how many readings it collected and the result:
   * `Hard iron offset (gauss)`: a constant shift caused by magnets and currents on the board.
   * `Soft iron scale`: a per-axis gain correction caused by nearby iron.
   * `Spread of the field magnitude: before X%, after Y%`: how far from a perfect sphere the readings are.  After calibration this should be much smaller than before, and under about 5% is good.
4. It writes two files:
   * `magnetometer-calibration.properties`: the offset and scale, read automatically by the normal run.
   * `magnetometer-samples.csv`: the raw readings (x,y,z in gauss), for plotting in a spreadsheet to see the sphere.

If it says "Not enough variation to calibrate", at least one axis was not turned far enough: repeat with more flipping.  Calibrate again whenever the board or what is mounted near it changes.

## Calibrating the gyroscope and accelerometer

```
java -jar target/InertialNavigator-0.1.jar calibrate-imu
```

This needs a keyboard: run it in an SSH session, not in the background.  Do it on a steady table, with the board mounted as it will be used.

**Step 1, gyroscope.**  Press Enter, then do not touch the board or the table for 5 seconds.  It prints:

* `Gyroscope bias (deg/s)`: the reading when the board is not turning.  This is subtracted from every later reading.  The datasheet allows up to +/-3.
* `Gyroscope noise at rest (deg/s)`: the scatter of the readings.  Expect a few hundredths of a degree per second.

If it says the board moved, repeat with the board perfectly still.

**Step 2, accelerometer.**  The board is rested on each of its six faces in turn.  Gravity is the reference: with an axis straight up the sensor should read +1 g, and -1 g straight down, so the difference gives each axis's offset and gain.

1. It lists the positions still needed, such as `PlusZUp` (the Z axis points at the ceiling) and `MinusZUp` (it points at the floor).
2. Rest the board on a face so that one axis points straight up or down, let go of it, and press Enter.
3. It checks the board was still, works out which face it is on from the readings and says what it found.  You do not need to know which way the axes point: each reading tells you.  A position between two faces is refused ("not square to an axis").  Repeating a position replaces the earlier reading.
4. When all six are recorded it prints:
   * `Accelerometer offset (g)`: the zero-g error on each axis.  The datasheet allows up to +/-0.04 g.  Left uncorrected, an offset of 0.02 g makes a position error of about 10 meters after 10 seconds.
   * `Accelerometer scale`: the gain correction.  It should be close to 1.

Type `q` and Enter to stop early; nothing is saved unless all six positions were recorded.

The results are saved in `gyro-calibration.properties` and `accelerometer-calibration.properties`, and the normal run applies them automatically.  Calibrate again if the board is remounted.

The six face names also tell you the sensor's axis directions (note which axis was up for each).  That matters later: on some BerryIMU boards the magnetometer and accelerometer axes are not oriented the same way.

## Getting data off the Pi

Over the nano router's network (adjust the address):

```
scp root@192.168.1.33:/shared/InertialNavigator/magnetometer-samples.csv .
```

Suggested `.gitignore` lines, since these files belong to one board and one setup:

```
magnetometer-samples.csv
magnetometer-calibration.properties
gyro-calibration.properties
accelerometer-calibration.properties
```

# Checking a chip from the shell

If a sensor prints "no readings" or all zeros, look at what the program configured, with `i2cget` (the bus is 1; add `-f` if it says the device is busy).  For the IMU (0x6a), run this after a normal run (the chip keeps its settings until power is removed):

```
for r in 0x0f 0x10 0x11 0x12; do printf "%s=" $r; i2cget -y 1 0x6a $r; done
```

Expected: `0x0f=0x6a`, `0x10=0x48`, `0x11=0x44`, `0x12=0x44`.  Power-on defaults (`0x00 0x00 0x04`) mean the configuration writes never reached the chip.  The BMP388 (0x77): `0x00` reads `0x50`, and `0x1b` reads `0x33` once it is measuring.  Settings are lost when the board loses power, so they are written again on every run.

# Code layout

| Package | What it holds |
|---|---|
| `in` | `InertialNavigator`, the main program |
| `device` | one class per chip (register map, raw reads), the `I2CBus` interface, and `I2CSupport` (byte assembly and NMEA validation) |
| `device.nmea` | NMEA line assembly and the RMC and GGA parsers |
| `device.ublox` | u-blox message checksum |
| `control` | one controller per chip (behavior built on the device classes) |
| `calibration` | magnetometer, gyroscope and accelerometer calibrations, and the stillness detector |
| `math` | `Vector3`, `Barometry` (pressure to height) |

`device.PressureCoefficients` holds the BMP388 factory calibration and the compensation formulas from its datasheet.  `control.AccelerometerController` drives both the gyroscope and the accelerometer, since they are one chip (the LSM6DSL).

Unit tests mirror the packages under `src/test`.  `FakeI2CBus` and `FakeGpsPort` stand in for hardware.

# Status

| Area | State |
|---|---|
| Build and tests | working |
| I2C byte helpers and bus abstraction | done |
| GPS over I2C: read, assemble, parse RMC and GGA, quality gate | done, verified on the board |
| Magnetometer: read, scale to gauss, calibrate | done, verified on the board |
| Gyroscope and accelerometer (LSM6DSL): read in g and deg/s, gyro bias and six-position accelerometer calibration, stillness detector | done, verified on the board |
| Barometer (BMP388): reset, configure, compensate to degrees C and pascals, pressure to height | done, awaiting a first run on the board |
| Navigation core (attitude, integration, zero-velocity updates) | not started |
| Logging, replay and GPS-aided correction | not started |

`Gps.configure()` (a u-blox port configuration message) is kept but not called, because the receiver already streams NMEA over I2C.
