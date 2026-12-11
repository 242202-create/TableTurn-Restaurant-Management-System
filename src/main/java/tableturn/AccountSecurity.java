package tableturn;

import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Centralizes account password and phone validation rules.
 */
final class AccountSecurity {
    private static final int PBKDF2_ITERATIONS = 120_000;
    private static final int PBKDF2_BITS = 256;
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final int MAX_PASSWORD_LENGTH = 64;

    private AccountSecurity() {
    }

    /**
     * Hashes a password using the application's PBKDF2 policy.
     *
     * @param password clear-text password
     * @param salt random password salt
     * @return hexadecimal password hash
     */
    static String hashPassword(String password, byte[] salt) {
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] encoded = factory.generateSecret(new PBEKeySpec(
                    password.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_BITS)).getEncoded();
            return toHex(encoded);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not derive account password hash", exception);
        }
    }

    /**
     * Converts hexadecimal storage data to bytes.
     *
     * @param value hexadecimal string
     * @return decoded bytes
     */
    static byte[] decodeHex(String value) {
        byte[] bytes = new byte[value.length() / 2];
        for (int index = 0; index < bytes.length; index++) {
            bytes[index] = (byte) Integer.parseInt(
                    value.substring(2 * index, 2 * index + 2), 16);
        }
        return bytes;
    }

    /**
     * Normalizes Pakistani mobile numbers to 0300... format.
     *
     * @param raw supplied phone number
     * @return normalized phone number
     * @throws ApiException when the phone number is invalid
     */
    static String normalizePhone(String raw) {
        String digits = raw == null ? "" : raw.replaceAll("\\D", "");
        if (digits.startsWith("92") && digits.length() == 12) {
            digits = "0" + digits.substring(2);
        }
        if (digits.length() == 10 && digits.startsWith("3")) {
            digits = "0" + digits;
        }
        if (!digits.matches("03\\d{9}")) {
            throw new ApiException(400, "Enter a valid mobile number like 03001234567");
        }
        return digits;
    }

    /**
     * Checks the password length policy.
     *
     * @param password password to validate
     * @throws ApiException when the password is outside the allowed range
     */
    static void validatePassword(String password) {
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new ApiException(400, "Password must be at least 6 characters");
        }
        if (password.length() > MAX_PASSWORD_LENGTH) {
            throw new ApiException(400, "Password is too long (max 64)");
        }
    }

    /**
     * Compares two password hashes in constant time.
     *
     * @param expected stored hash
     * @param actual calculated hash
     * @return true when hashes match
     */
    static boolean hashesMatch(String expected, String actual) {
        return java.security.MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }

    private static String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            result.append(String.format("%02x", value & 0xff));
        }
        return result.toString();
    }
}
