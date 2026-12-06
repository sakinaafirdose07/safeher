package com.example.safeher.utils;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Normalization and format validation helpers for Indian vehicle registration numbers.
 * Note: A valid format only confirms syntactic correctness, not that a vehicle exists.
 */
public final class VehicleValidationUtils {

    // Standard Indian RTO format: e.g. MH12AB1234, DL01C1234, KA03MG9012
    private static final Pattern STANDARD_INDIAN_PLATE_PATTERN = Pattern.compile(
            "^[A-Z]{2}[0-9]{2}[A-Z]{1,3}[0-9]{4}$"
    );

    // Bharat (BH) series format: e.g. 22BH1234AA
    private static final Pattern BH_SERIES_PLATE_PATTERN = Pattern.compile(
            "^[0-9]{2}BH[0-9]{4}[A-Z]{1,2}$"
    );

    private VehicleValidationUtils() {
    }

    /**
     * Normalizes a registration number by removing all whitespace and converting to uppercase.
     *
     * @param rawInput Raw user input.
     * @return Normalized registration string, or empty string if input is null.
     */
    public static String normalizeRegistrationNumber(String rawInput) {
        if (rawInput == null) {
            return "";
        }
        return rawInput.replaceAll("\\s+", "").toUpperCase(Locale.US);
    }

    /**
     * Checks whether the given input matches a supported Indian private vehicle registration format.
     *
     * @param rawInput Raw or normalized registration number.
     * @return true if the normalized string matches a supported format; false otherwise.
     */
    public static boolean isValidFormat(String rawInput) {
        String normalized = normalizeRegistrationNumber(rawInput);
        if (normalized.isEmpty()) {
            return false;
        }
        return STANDARD_INDIAN_PLATE_PATTERN.matcher(normalized).matches()
                || BH_SERIES_PLATE_PATTERN.matcher(normalized).matches();
    }

    /**
     * Validates a registration number and returns a user-facing error message if invalid.
     *
     * @param rawInput Raw registration number input.
     * @return null if the format is valid; otherwise an error message.
     */
    public static String validateRegistrationNumber(String rawInput) {
        String normalized = normalizeRegistrationNumber(rawInput);
        if (normalized.isEmpty()) {
            return "Vehicle registration number is required";
        }
        if (!isValidFormat(normalized)) {
            return "Enter a valid Indian registration number (e.g., MH12AB1234 or 22BH1234AA)";
        }
        return null;
    }
}
