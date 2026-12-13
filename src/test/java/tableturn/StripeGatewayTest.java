package tableturn;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Tests Stripe webhook verification and parser boundaries without external network access.
 */
public class StripeGatewayTest {
    @Test
    public void verifyWebhook_validSignature_accepts() throws Exception {
        String secret = "test-signing-secret";
        String payload = "{\"type\":\"checkout.session.completed\",\"data\":{\"object\":{}}}";
        long timestamp = System.currentTimeMillis() / 1000;
        String signature = "t=" + timestamp + ",v1=" + hmac(secret, timestamp + "." + payload);

        Map<String, Object> event = StripeGateway.verifiedEvent(payload, signature, secret);

        assertEquals("checkout.session.completed", event.get("type"));
    }

    @Test
    public void verifyWebhook_invalidOrExpiredSignature_throws() {
        String payload = "{\"type\":\"test\"}";
        long timestamp = System.currentTimeMillis() / 1000 - 600;
        String signature = "t=" + timestamp + ",v1=bad";
        assertApiException(() -> StripeGateway.verifiedEvent(payload, signature, "secret"), 400);
        assertApiException(() -> StripeGateway.verifiedEvent(payload, null, "secret"), 400);
        assertApiException(() -> StripeGateway.verifiedEvent("x".repeat(1_000_001),
                "t=1,v1=bad", "secret"), 413);
    }

    @Test
    public void verifyWebhook_malformedPayload_throws() throws Exception {
        String secret = "secret";
        String payload = "{";
        long timestamp = System.currentTimeMillis() / 1000;
        String signature = "t=" + timestamp + ",v1=" + hmac(secret, timestamp + "." + payload);

        assertApiException(() -> StripeGateway.verifiedEvent(payload, signature, secret), 400);
    }

    @Test
    public void object_nonObjectValue_returnsEmptyMap() {
        assertTrue(StripeGateway.object("bad").isEmpty());
        assertEquals("value", StripeGateway.object(Map.of("key", "value")).get("key"));
    }

    private static String hmac(String secret, String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] bytes = mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte valueByte : bytes)
            result.append(String.format("%02x", valueByte & 0xff));
        return result.toString();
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
