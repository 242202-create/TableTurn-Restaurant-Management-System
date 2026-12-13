package tableturn;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Coordinates payment method and merchant configuration.
 */
final class PaymentConfigurationService {
    private final Store store;

    PaymentConfigurationService(Store store) {
        this.store = store;
    }

    Map<String, Object> paymentMethods() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("methods", store.paymentMethodRecords());
        Map<String, Boolean> configured = new LinkedHashMap<>();
        for (String method : store.paymentMethodRecords().keySet()) {
            configured.put(method, paymentMethodConfigured(method));
        }
        result.put("configured", configured);
        return result;
    }

    Map<String, Object> setPaymentMethod(
            String method, boolean enabled, String actor) {
        String normalized = method.toUpperCase(Locale.ROOT);
        if (!store.paymentMethodRecords().containsKey(normalized)) {
            throw new ApiException(400, "Unknown payment method");
        }
        if ("CASH".equals(normalized) && !enabled) {
            throw new ApiException(400,
                    "Cash is the mandatory fallback payment method");
        }
        if (enabled && !paymentMethodConfigured(normalized)) {
            throw new ApiException(400,
                    "Configure this payment method before enabling it");
        }
        store.paymentMethodRecords().put(normalized, enabled);
        store.auditForService(actor, "PAYMENT_METHOD_UPDATED", normalized,
                Map.of("enabled", enabled));
        store.persistForService();
        return paymentMethods();
    }

    boolean paymentMethodConfigured(String method) {
        if ("CASH".equals(method)) {
            return true;
        }
        if ("JAZZCASH".equals(method) || "EASYPAISA".equals(method)) {
            return !store.cleanForService(
                    store.merchantValueForService(method + "_ACCOUNT_NUMBER"), 1)
                    .isEmpty();
        }
        if (isStripePaymentMethod(method)) {
            return stripePaymentConfigured();
        }
        return false;
    }

    Map<String, Object> merchantSettingsView() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("environment",
                store.merchantSettingsForService().getOrDefault(
                        "environment", "sandbox"));
        String baseUrl = store.merchantValueForService("STRIPE_PUBLIC_BASE_URL");
        result.put("publicBaseUrl", baseUrl);
        result.put("webhookUrl", baseUrl.isEmpty() ? "" : baseUrl.replaceAll("/+$", "")
                + "/api/payment/webhook"
                + (store.isDefaultForService() ? "" : "?r="
                        + java.net.URLEncoder.encode(store.slug,
                                java.nio.charset.StandardCharsets.UTF_8)));
        result.put("jazzCashConfigured", configured("JAZZCASH"));
        result.put("easyPaisaConfigured", configured("EASYPAISA"));
        result.put("stripeSecretConfigured",
                !store.merchantValueForService("STRIPE_SECRET_KEY").isEmpty());
        result.put("stripeWebhookConfigured",
                !store.merchantValueForService("STRIPE_WEBHOOK_SECRET").isEmpty());
        result.put("cardConfigured", paymentMethodConfigured("CREDIT_CARD"));
        result.put("onlineConfigured", paymentMethodConfigured("ONLINE"));
        result.put("stripeCurrency",
                store.merchantValueForService("STRIPE_CURRENCY"));
        result.put("credentialsStoredServerSide", true);
        copyMerchantValue(result, "jazzCashAccountName", "JAZZCASH_ACCOUNT_NAME");
        copyMerchantValue(result, "jazzCashAccountNumber", "JAZZCASH_ACCOUNT_NUMBER");
        copyMerchantValue(result, "jazzCashInstructions", "JAZZCASH_INSTRUCTIONS");
        copyMerchantValue(result, "easyPaisaAccountName", "EASYPAISA_ACCOUNT_NAME");
        copyMerchantValue(result, "easyPaisaAccountNumber", "EASYPAISA_ACCOUNT_NUMBER");
        copyMerchantValue(result, "easyPaisaInstructions", "EASYPAISA_INSTRUCTIONS");
        return result;
    }

    Map<String, Object> updateMerchantSettings(
            Map<String, Object> input, String actor) {
        for (String key : new String[]{"STRIPE_SECRET_KEY", "STRIPE_WEBHOOK_SECRET"}) {
            String value = store.cleanForService(input.get(key), 300);
            if (!value.isEmpty()) {
                store.merchantSettingsForService().put(key, value);
            }
        }
        for (String key : new String[]{
                "JAZZCASH_ACCOUNT_NAME", "JAZZCASH_ACCOUNT_NUMBER",
                "JAZZCASH_INSTRUCTIONS", "EASYPAISA_ACCOUNT_NAME",
                "EASYPAISA_ACCOUNT_NUMBER", "EASYPAISA_INSTRUCTIONS"}) {
            if (input.containsKey(key)) {
                store.merchantSettingsForService().put(key,
                        store.cleanForService(input.get(key), 200));
            }
        }
        if (input.containsKey("environment")) {
            store.merchantSettingsForService().put("environment",
                    store.cleanForService(input.get("environment"), 20));
        }
        if (input.containsKey("STRIPE_PUBLIC_BASE_URL")) {
            String base = store.cleanForService(
                    input.get("STRIPE_PUBLIC_BASE_URL"), 300);
            validateBaseUrl(base);
            store.merchantSettingsForService().put(
                    "STRIPE_PUBLIC_BASE_URL", base.replaceAll("/+$", ""));
        }
        if (input.containsKey("STRIPE_CURRENCY")) {
            String code = store.cleanForService(
                    input.get("STRIPE_CURRENCY"), 3).toLowerCase(Locale.ROOT);
            if (!code.matches("[a-z]{3}")) {
                throw new ApiException(400,
                        "Stripe currency must be a 3-letter ISO currency code");
            }
            store.merchantSettingsForService().put("STRIPE_CURRENCY", code);
        }
        store.auditForService(actor, "MERCHANT_SETTINGS_UPDATED",
                "MERCHANT", Map.of("changed", true));
        store.persistForService();
        return merchantSettingsView();
    }

    private boolean configured(String method) {
        return !store.cleanForService(
                store.merchantValueForService(method + "_ACCOUNT_NUMBER"), 1)
                .isEmpty();
    }

    private boolean stripePaymentConfigured() {
        return !store.merchantValueForService("STRIPE_SECRET_KEY").isEmpty()
                && !store.merchantValueForService("STRIPE_WEBHOOK_SECRET").isEmpty()
                && !store.merchantValueForService("STRIPE_PUBLIC_BASE_URL").isEmpty()
                && store.merchantValueForService("STRIPE_CURRENCY")
                        .matches("(?i)[a-z]{3}");
    }

    private static boolean isStripePaymentMethod(String method) {
        return "DEBIT_CARD".equals(method)
                || "CREDIT_CARD".equals(method)
                || "ONLINE".equals(method);
    }

    private void copyMerchantValue(
            Map<String, Object> result, String resultKey, String merchantKey) {
        result.put(resultKey, store.merchantValueForService(merchantKey));
    }

    private static void validateBaseUrl(String base) {
        if (base.isEmpty()) {
            return;
        }
        try {
            URI uri = URI.create(base);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                    || uri.getRawFragment() != null
                    || (uri.getRawPath() != null && !uri.getRawPath().isEmpty()
                            && !uri.getRawPath().equals("/"))) {
                throw new ApiException(400,
                        "Public website URL must be an HTTPS site origin "
                                + "without query or fragment");
            }
        } catch (IllegalArgumentException exception) {
            throw new ApiException(400, "Public website URL is invalid");
        }
    }
}
