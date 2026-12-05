package com.transport.validation;

import com.transport.exception.BadRequestException;

import java.util.regex.Pattern;

/**
 * Normalizes and validates Indian 10-digit mobile numbers (+91 / 0 prefix optional).
 */
public final class IndianMobileValidator {

    private static final Pattern INDIAN_MOBILE_PATTERN = Pattern.compile("^[6-9]\\d{9}$");

    private IndianMobileValidator() {}

    public static String normalizeAndValidate(String rawMobile) {
        if (rawMobile == null || rawMobile.isBlank()) {
            throw new BadRequestException("Mobile number is required", "INVALID_MOBILE_NUMBER");
        }
        String digits = rawMobile.replaceAll("[\\s\\-()]+", "");
        if (digits.startsWith("+91")) {
            digits = digits.substring(3);
        } else if (digits.startsWith("91") && digits.length() == 12) {
            digits = digits.substring(2);
        } else if (digits.startsWith("0") && digits.length() == 11) {
            digits = digits.substring(1);
        }
        if (!INDIAN_MOBILE_PATTERN.matcher(digits).matches()) {
            throw new BadRequestException(
                    "Enter a valid 10-digit Indian mobile number starting with 6, 7, 8, or 9",
                    "INVALID_MOBILE_NUMBER");
        }
        return "+91" + digits;
    }
}
