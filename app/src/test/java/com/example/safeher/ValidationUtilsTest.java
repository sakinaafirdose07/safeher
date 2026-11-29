package com.example.safeher;

import com.example.safeher.utils.ValidationUtils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

/**
 * Unit tests for SafeHer input validation helpers.
 */
public class ValidationUtilsTest {

    @Test
    public void validateFullName_acceptsValidName() {
        assertNull(ValidationUtils.validateFullName("Ananya Sharma"));
    }

    @Test
    public void validateFullName_rejectsBlankOrTooShort() {
        assertNotNull(ValidationUtils.validateFullName(""));
        assertNotNull(ValidationUtils.validateFullName(" "));
        assertNotNull(ValidationUtils.validateFullName("A"));
    }

    @Test
    public void validateEmail_checksFormat() {
        assertNull(ValidationUtils.validateEmail("user@example.com"));
        assertNotNull(ValidationUtils.validateEmail("invalid-email"));
        assertNotNull(ValidationUtils.validateEmail(""));
    }

    @Test
    public void validatePhoneNumber_acceptsTenToFifteenDigits() {
        assertNull(ValidationUtils.validatePhoneNumber("9876543210"));
        assertNull(ValidationUtils.validatePhoneNumber("+91 98765-43210"));
        assertNotNull(ValidationUtils.validatePhoneNumber("12345"));
        assertNotNull(ValidationUtils.validatePhoneNumber("98765abc10"));
    }

    @Test
    public void validatePasswordAndConfirm_enforcesLengthAndMatch() {
        assertNull(ValidationUtils.validatePassword("secret1"));
        assertNotNull(ValidationUtils.validatePassword("12345"));
        assertNull(ValidationUtils.validateConfirmPassword("secret1", "secret1"));
        assertNotNull(ValidationUtils.validateConfirmPassword("secret1", "secret2"));
    }

    @Test
    public void extractDigitsAndNormalize_worksCorrectly() {
        assertEquals("919876543210", ValidationUtils.extractDigits("+91 98765-43210"));
        assertEquals("+91 9876543210", ValidationUtils.normalizePhoneNumber("  +91   9876543210  "));
    }
}
