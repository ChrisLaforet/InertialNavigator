package com.chrislaforetsoftware.calibration;

import com.chrislaforetsoftware.math.Vector3;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Reading and writing the small properties files the calibrations are kept in.
 */
final class CalibrationFile {

    private CalibrationFile() {
        // maintains this class as a static class
    }

    static void putVector(Properties properties, String name, Vector3 vector) {
        properties.setProperty(name + "X", Double.toString(vector.getX()));
        properties.setProperty(name + "Y", Double.toString(vector.getY()));
        properties.setProperty(name + "Z", Double.toString(vector.getZ()));
    }

    static void write(Path path, Properties properties, String comment) throws IOException {
        try (OutputStream output = Files.newOutputStream(path)) {
            properties.store(output, comment);
        }
    }

    static Properties read(Path path) throws IOException {
        final Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(path)) {
            properties.load(input);
        }
        return properties;
    }

    /** Reads name + X, Y and Z as a vector; a missing or non numeric value is reported as an IOException. */
    static Vector3 getVector(Properties properties, String name, Path path) throws IOException {
        try {
            return new Vector3(number(properties, name + "X"), number(properties, name + "Y"), number(properties, name + "Z"));
        } catch (NumberFormatException e) {
            throw new IOException("Not a valid calibration file: " + path, e);
        }
    }

    private static double number(Properties properties, String key) {
        final String value = properties.getProperty(key);
        if (value == null) {
            throw new NumberFormatException("missing " + key);
        }
        return Double.parseDouble(value);
    }
}
