package tableturn;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class StripeGateway {
    private static final HttpClient CLIENT = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10)).build();

    private StripeGateway() {}

    static Map<String, Object> createCheckout(String secretKey, String currency, long amountMinor,
            String successUrl, String cancelUrl, String restaurant, int orderId, int attempt)
            throws IOException, InterruptedException {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("mode", "payment");
        fields.put("success_url", successUrl);
        fields.put("cancel_url", cancelUrl);
        fields.put("client_reference_id", restaurant + ":" + orderId);
        fields.put("metadata[order_id]", String.valueOf(orderId));
        fields.put("metadata[restaurant_slug]", restaurant);
        fields.put("line_items[0][price_data][currency]", currency);
        fields.put("line_items[0][price_data][unit_amount]", String.valueOf(amountMinor));
        fields.put("line_items[0][price_data][product_data][name]", "Restaurant order #" + orderId);
        fields.put("line_items[0][quantity]", "1");
        StringBuilder form = new StringBuilder();
        for (Map.Entry<String, String> field : fields.entrySet()) {
            if (form.length() > 0) form.append('&');
            form.append(encode(field.getKey())).append('=').append(encode(field.getValue()));
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.stripe.com/v1/checkout/sessions"))
            .timeout(Duration.ofSeconds(20))
            .header("Authorization", "Bearer " + secretKey)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Idempotency-Key", "tableturn-" + restaurant + "-" + orderId + "-" + attempt)
            .POST(HttpRequest.BodyPublishers.ofString(form.toString()))
            .build();
        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        Map<String, Object> result = object(Json.parse(response.body()));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            Object error = result.get("error");
            String message = error instanceof Map ? Json.s(object(error).get("message")) : "";
            throw new ApiException(502, message.isEmpty() ? "Stripe could not start checkout" : message);
        }
        if (Json.s(result.get("id")).isEmpty() || Json.s(result.get("url")).isEmpty())
            throw new ApiException(502, "Stripe returned an invalid checkout session");
        return result;
    }

    static Map<String, Object> getCheckout(String secretKey, String sessionId)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                "https://api.stripe.com/v1/checkout/sessions/" + encode(sessionId)))
            .timeout(Duration.ofSeconds(20))
            .header("Authorization", "Bearer " + secretKey)
            .GET()
            .build();
        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 404) return null;
        Map<String, Object> result = object(Json.parse(response.body()));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            Object error = result.get("error");
            String message = error instanceof Map ? Json.s(object(error).get("message")) : "";
            throw new ApiException(502, message.isEmpty() ? "Could not retrieve Stripe checkout session" : message);
        }
        return result;
    }

    static Map<String, Object> createRefund(String secretKey, String paymentIntent, long amountMinor,
            String orderId, String refundId) throws IOException, InterruptedException {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("payment_intent", paymentIntent);
        fields.put("amount", String.valueOf(amountMinor));
        fields.put("metadata[tableturn_order_id]", orderId);
        fields.put("metadata[tableturn_refund_id]", refundId);
        StringBuilder form = new StringBuilder();
        for (Map.Entry<String, String> field : fields.entrySet()) {
            if (form.length() > 0) form.append('&');
            form.append(encode(field.getKey())).append('=').append(encode(field.getValue()));
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.stripe.com/v1/refunds"))
            .timeout(Duration.ofSeconds(20))
            .header("Authorization", "Bearer " + secretKey)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Idempotency-Key", "tableturn-refund-" + refundId)
            .POST(HttpRequest.BodyPublishers.ofString(form.toString()))
            .build();
        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        Map<String, Object> result = object(Json.parse(response.body()));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            Object error = result.get("error");
            String message = error instanceof Map ? Json.s(object(error).get("message")) : "";
            throw new ApiException(502, message.isEmpty() ? "Stripe could not start the refund" : message);
        }
        if (Json.s(result.get("id")).isEmpty())
            throw new ApiException(502, "Stripe returned an invalid refund");
        return result;
    }

    static Map<String, Object> verifiedEvent(String payload, String signature, String signingSecret) {
        if (payload.length() > 1_000_000) throw new ApiException(413, "Webhook payload is too large");
        if (signature == null || signature.isBlank()) throw new ApiException(400, "Stripe signature is required");
        long timestamp = -1;
        java.util.List<String> signedValues = new java.util.ArrayList<>();
        for (String part : signature.split(",")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length != 2) continue;
            if (pair[0].equals("t")) {
                try { timestamp = Long.parseLong(pair[1]); } catch (NumberFormatException ignored) { timestamp = -1; }
            } else if (pair[0].equals("v1")) signedValues.add(pair[1]);
        }
        long now = System.currentTimeMillis() / 1000;
        if (timestamp < now - 300 || timestamp > now + 300 || signedValues.isEmpty())
            throw new ApiException(400, "Invalid or expired Stripe signature");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = toHex(mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8)))
                .getBytes(StandardCharsets.US_ASCII);
            boolean matched = false;
            for (String value : signedValues)
                matched |= MessageDigest.isEqual(expected, value.getBytes(StandardCharsets.US_ASCII));
            if (!matched)
                throw new ApiException(400, "Invalid Stripe signature");
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Could not verify Stripe webhook", e);
        }
        try {
            return object(Json.parse(payload));
        } catch (RuntimeException e) {
            throw new ApiException(400, "Invalid Stripe webhook payload");
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> object(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : new LinkedHashMap<>();
    }

    private static String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format("%02x", value & 0xff));
        return result.toString();
    }
}
