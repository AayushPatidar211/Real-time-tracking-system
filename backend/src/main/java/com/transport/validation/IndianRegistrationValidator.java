package com.transport.validation;

import com.transport.exception.BadRequestException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Normalizes and validates Indian vehicle registration numbers (standard state format & BH-series format).
 * Note: Format validation confirms structural validity only and does not prove vehicle ownership.
 */
public final class IndianRegistrationValidator {

    // Standard format e.g., MP09AB1234, MH12DE1433, DL1CA1234, KA01A1234
    private static final Pattern STANDARD_FORMAT = Pattern.compile("^[A-Z]{2}[0-9]{1,2}[A-Z]{0,3}[0-9]{4}$");
    // Bharat series format e.g., 22BH1234AB
    private static final Pattern BH_FORMAT = Pattern.compile("^[0-9]{2}BH[0-9]{4}[A-Z]{1,2}$");

    private IndianRegistrationValidator() {}

    public static String normalizeAndValidate(String rawRegistration) {
        if (rawRegistration == null || rawRegistration.isBlank()) {
            throw new BadRequestException("Bus registration number is required", "INVALID_REGISTRATION_NUMBER");
        }
        String normalized = rawRegistration.trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("[\\s\\-]+", "");
        if (!STANDARD_FORMAT.matcher(normalized).matches() && !BH_FORMAT.matcher(normalized).matches()) {
            throw new BadRequestException(
                    "Enter a valid Indian vehicle registration number (e.g., MP09AB1234 or 22BH1234AB)",
                    "INVALID_REGISTRATION_NUMBER");
        }
        return normalized;
    }
}
