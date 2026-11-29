package com.example.safeher.utils;

import java.util.regex.Pattern;

/**
 * Input validation helpers for authentication, profile editing, and emergency contacts.
 */
public final class ValidationUtils {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    );

    private static final Pattern ALLOWED_PHONE_CHARS = Pattern.compile("^[+0-9\\s()-]+$");

    private ValidationUtils() {
    }

    public static String validateFullName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "Full name is required";
        }
        if (name.trim().length() < 2) {
            return "Full name must be at least 2 characters";
        }
        return null;
    }

    public static String validateContactName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "Contact name is required";
        }
        if (name.trim().length() < 2) {
            return "Contact name must be at least 2 characters";
        }
        return null;
    }

    public static String validateEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            return "Email address is required";
        }
        if (!EMAIL_PATTERN.matcher(email.trim()).matches()) {
            return "Enter a valid email address";
        }
        return null;
    }

    public static String validatePhoneNumber(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            return "Phone number is required";
        }
        String trimmed = phone.trim();
        if (!ALLOWED_PHONE_CHARS.matcher(trimmed).matches()) {
            return "Enter a valid phone number";
        }
        String digitsOnly = extractDigits(trimmed);
        if (digitsOnly.length() < 10 || digitsOnly.length() > 15) {
            return "Phone number must contain 10 to 15 digits";
        }
        return null;
    }

    public static String validatePassword(String password) {
        if (password == null || password.isEmpty()) {
            return "Password is required";
        }
        if (password.length() < 6) {
            return "Password must be at least 6 characters";
        }
        return null;
    }

    public static String validateConfirmPassword(String password, String confirmPassword) {
        if (confirmPassword == null || confirmPassword.isEmpty()) {
            return "Please confirm your password";
        }
        if (!confirmPassword.equals(password)) {
            return "Passwords do not match";
        }
        return null;
    }

    public static String normalizePhoneNumber(String phone) {
        if (phone == null) {
            return "";
        }
        return phone.trim().replaceAll("\\s+", " ");
    }

    public static String extractDigits(String phone) {
        if (phone == null) {
            return "";
        }
        return phone.replaceAll("[^0-9]", "");
    }
}
