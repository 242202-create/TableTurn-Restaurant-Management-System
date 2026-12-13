package tableturn;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Tests account security boundaries and normalization.
 */
public class AccountSecurityTest {
    @Test
    public void normalizePhone_supportedFormats_returnsNormalized() {
        assertEquals("03001234567", AccountSecurity.normalizePhone("0300 1234567"));
        assertEquals("03001234567", AccountSecurity.normalizePhone("+92 300 1234567"));
        assertEquals("03001234567", AccountSecurity.normalizePhone("923001234567"));
    }

    @Test
    public void normalizePhone_invalidFormats_throws() {
        assertApiException(() -> AccountSecurity.normalizePhone("123"), 400);
        assertApiException(() -> AccountSecurity.normalizePhone(null), 400);
    }

    @Test
    public void validatePassword_lengthBoundaries_enforcesLimits() {
        AccountSecurity.validatePassword("123456");
        AccountSecurity.validatePassword("x".repeat(64));
        assertApiException(() -> AccountSecurity.validatePassword("12345"), 400);
        assertApiException(() -> AccountSecurity.validatePassword("x".repeat(65)), 400);
    }

    @Test
    public void hashPassword_samePassword_matches() {
        byte[] salt = new byte[]{1, 2, 3, 4};
        String hash = AccountSecurity.hashPassword("secret123", salt);

        assertTrue(AccountSecurity.hashesMatch(hash,
                AccountSecurity.hashPassword("secret123", salt)));
        assertFalse(AccountSecurity.hashesMatch(hash,
                AccountSecurity.hashPassword("wrong123", salt)));
    }

    private void assertApiException(Runnable action, int code) {
        try {
            action.run();
            fail("Expected ApiException");
        } catch (ApiException exception) {
            assertEquals(code, exception.code);
        }
    }
}
