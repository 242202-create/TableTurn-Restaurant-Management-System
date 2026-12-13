package tableturn;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Broad black-box and white-box coverage for the Store workflows.
 */
public class StoreCoverageTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void staffWorkflow_settingsMenuAndQr_succeeds() {
        Store store = store();
        store.addStaff(Map.of("username", "manager", "role", "MANAGER",
                "password", "manager123"));
        Map<String, Object> login = store.login("manager", "manager123", "127.0.0.1");
        assertEquals("MANAGER", login.get("role"));
        assertEquals(1, store.adminStaff().size());

        store.setStaffPassword("manager", "manager456");
        assertEquals("MANAGER", store.login("manager", "manager456", "127.0.0.1").get("role"));

        Map<String, Object> settings = store.updateSettings(Map.of(
                "restaurantName", "Coverage Restaurant",
                "tables", 12.0,
                "taxPercent", 7.5,
                "tagline", "Test",
                "currency", "Rs",
                "prepMinutes", 20.0,
                "restaurantOpen", true));
        assertEquals("Coverage Restaurant", settings.get("restaurantName"));
        assertEquals(12, settings.get("tables"));

        Map<String, Object> item = store.addMenu(Map.of(
                "name", "Pizza", "category", "Main", "price", 500.0,
                "description", "Large", "available", true));
        int itemId = ((Number) item.get("id")).intValue();
        store.updateMenu(itemId, Map.of("name", "Pizza Deluxe", "price", 550.0));
        assertFalse((Boolean) store.setAvailability(itemId, false).get("available"));
        assertTrue((Boolean) store.setAvailability(itemId, true).get("available"));
        assertEquals(1, store.menuList().size());

        Map<String, Object> tokens = store.qrTokens();
        @SuppressWarnings("unchecked")
        List<Object> tables = (List<Object>) tokens.get("tables");
        Map<?, ?> first = (Map<?, ?>) tables.get(0);
        assertTrue(store.checkTable("1", String.valueOf(first.get("key"))).containsKey("ok"));
        assertEquals(12, ((List<?>) store.rotateQrKeys().get("tables")).size());
        store.deleteMenu(itemId);
        assertTrue(store.menuList().isEmpty());
    }

    @Test
    public void customerWorkflow_orderPaymentRefundReport_succeeds() {
        Store store = store();
        store.addMenu(Map.of("name", "Tea", "price", 100.0));
        Map<String, Object> signup = store.signup(Map.of(
                "name", "Ayesha", "phone", "+92 300 1234567", "password", "test123"),
                "127.0.0.1");
        Store.Session customer = store.session(String.valueOf(signup.get("token")));
        assertNotNull(customer);
        assertEquals("CUSTOMER", customer.role());
        assertTrue(store.customerMe(customer).containsKey("customer"));

        Map<String, Object> order = store.createOrder(Map.of(
                "type", "PARCEL",
                "paymentMethod", "CASH",
                "items", List.of(Map.of("itemId", 1.0, "qty", 2.0))),
                customer);
        int orderId = ((Number) order.get("id")).intValue();
        assertEquals(1, store.customerOrders(customer).size());
        assertEquals(orderId, ((Number) store.getOrder(orderId, customer).get("id")).intValue());

        store.setStatus(orderId, "ACCEPTED", "ADMIN");
        store.setStatus(orderId, "PREPARING", "KITCHEN");
        assertEquals(30, store.setEta(orderId, 30).get("etaMinutes"));
        store.setStatus(orderId, "READY", "KITCHEN");
        store.pay(orderId, 210);
        store.setStatus(orderId, "COMPLETED", "KITCHEN");
        assertEquals("PAID", store.getOrder(orderId, customer).get("paymentStatus"));

        Map<String, Object> refund = store.requestRefund(orderId, 50, "Wrong item", "admin");
        assertEquals("PENDING", refund.get("status"));
        store.processRefund(String.valueOf(refund.get("id")), "APPROVE", "admin", "");
        store.processRefund(String.valueOf(refund.get("id")), "COMPLETE", "admin", "");
        assertEquals(1, store.refundList().size());
        assertEquals(1, store.customerRefunds(customer).size());

        Map<String, Object> report = store.reports(Map.of());
        assertEquals(1, report.get("totalOrders"));
        assertEquals(1, report.get("completed"));
        assertTrue(store.transactions(Map.of()).size() >= 1);
        assertTrue(store.paymentOverview().containsKey("revenue"));
        assertTrue(store.auditLogs().size() >= 1);
    }

    @Test
    public void feedbackWorkflow_chatAndNotifications_succeeds() {
        Store store = store();
        store.addStaff(Map.of("username", "admin", "role", "ADMIN",
                "password", "admin123"));
        store.addMenu(Map.of("name", "Biryani", "price", 400.0));
        Map<String, Object> signup = store.signup(Map.of(
                "name", "Bilal", "phone", "03001234567", "password", "test123"),
                "127.0.0.1");
        Store.Session customer = store.session(String.valueOf(signup.get("token")));
        Map<String, Object> order = store.createOrder(Map.of(
                "type", "PARCEL", "paymentMethod", "CASH",
                "items", List.of(Map.of("itemId", 1.0, "qty", 1.0))),
                customer);
        int orderId = ((Number) order.get("id")).intValue();
        store.setStatus(orderId, "ACCEPTED", "ADMIN");
        store.setStatus(orderId, "PREPARING", "KITCHEN");
        store.setStatus(orderId, "READY", "KITCHEN");

        Map<String, Object> feedback = new LinkedHashMap<>();
        feedback.put("orderId", orderId);
        feedback.put("type", "FOOD");
        feedback.put("itemId", 1);
        feedback.put("rating", 5);
        feedback.put("quality", 5);
        feedback.put("taste", 5);
        feedback.put("quantity", 4);
        feedback.put("presentation", 5);
        feedback.put("price", 4);
        feedback.put("review", "Excellent");
        Map<String, Object> submitted = store.submitFeedback(feedback, customer);
        String feedbackId = String.valueOf(submitted.get("id"));
        Store.Session admin = staffSession(store, "admin", "admin123");
        store.replyFeedback(feedbackId, "Thank you", admin);
        store.updateFeedbackStatus(feedbackId, "RESOLVED", admin);
        assertEquals(1, store.feedbackList(admin).size());
        assertEquals(1, store.customerFeedback(customer).size());

        Map<String, Object> chat = store.postChatMessage("", "Hello", "GENERAL", orderId, customer);
        String conversationId = String.valueOf(chat.get("id"));
        store.postChatMessage(conversationId, "We will help", "", 0, admin);
        assertEquals(1, store.listChats(customer).size());
        assertTrue(store.customerNotifications(customer).size() >= 2);
    }

    @Test
    public void persistence_invalidPartitions_rejectedAndRoundTrips() {
        Path file = folder.getRoot().toPath().resolve("tableturn.json");
        Store store = new Store("coverage", file, false);
        store.load();
        assertEquals("03001234567", Store.normPhone("+92 300 1234567"));
        assertThrows(ApiException.class, () -> Store.normPhone("123"));
        assertThrows(ApiException.class, () -> store.resetCustomerPassword(999));
        assertThrows(ApiException.class,
                () -> Store.resetRestaurantAdmin("missing-restaurant", "owner", "newpass123"));
        assertThrows(ApiException.class, () -> store.menuImage(999));
        assertThrows(ApiException.class, store::logoImage);
        assertThrows(ApiException.class, store::pamphletImage);
        assertThrows(ApiException.class, () -> store.addStaff(Map.of(
                "username", "x", "role", "ADMIN", "password", "short")));
        assertThrows(ApiException.class, () -> store.updateSettings(Map.of(
                "restaurantName", "Bad", "tables", 101.0, "taxPercent", 5.0)));
        assertThrows(ApiException.class, () -> store.setPaymentMethod("UNKNOWN", true, "admin"));

        store.addMenu(Map.of("name", "Tea", "price", 100.0));
        Store restored = new Store("coverage", file, false);
        restored.load();
        assertEquals(1, restored.menuList().size());
        assertTrue(restored.config().containsKey("restaurantName"));
        assertTrue(restored.eta().containsKey("minutes"));
    }

    @Test
    public void idGeneration_concurrentAccess_staysUnique() {
        Store store = store();
        Set<Integer> menuIds = IntStream.range(0, 1000).parallel()
                .mapToObj(index -> store.nextMenuIdForService())
                .collect(Collectors.toSet());
        Set<Integer> customerIds = IntStream.range(0, 1000).parallel()
                .mapToObj(index -> store.nextCustomerIdForService())
                .collect(Collectors.toSet());
        assertEquals(1000, menuIds.size());
        assertEquals(1000, customerIds.size());
    }

    @Test
    public void configuration_walletAndStripeBranches_behaveCorrectly() {
        Store store = store();
        store.addMenu(Map.of("name", "Burger", "price", 500.0));
        Map<String, Object> merchant = store.updateMerchantSettings(Map.of(
                "JAZZCASH_ACCOUNT_NAME", "Test Seller",
                "JAZZCASH_ACCOUNT_NUMBER", "03001112222",
                "JAZZCASH_INSTRUCTIONS", "Use exact amount",
                "STRIPE_PUBLIC_BASE_URL", "https://example.test",
                "STRIPE_CURRENCY", "usd"), "admin");
        assertTrue((Boolean) merchant.get("jazzCashConfigured"));
        assertEquals("usd", merchant.get("stripeCurrency"));
        store.setPaymentMethod("JAZZCASH", true, "admin");
        assertTrue(store.paymentMethods().containsKey("methods"));

        Map<String, Object> signup = store.signup(Map.of(
                "name", "Wallet Customer", "phone", "03001112222",
                "password", "test123"), "127.0.0.1");
        Store.Session customer = store.session(String.valueOf(signup.get("token")));
        Map<String, Object> order = store.createOrder(Map.of(
                "type", "PARCEL", "paymentMethod", "JAZZCASH",
                "items", List.of(Map.of("itemId", 1.0, "qty", 1.0))),
                customer);
        int orderId = ((Number) order.get("id")).intValue();
        store.submitWalletReference(orderId, customer, "TXN-12345");
        store.confirmPayment(orderId, "PAID", "TXN-12345");
        assertEquals("PAID", store.getOrder(orderId, customer).get("paymentStatus"));

        assertThrows(ApiException.class,
                () -> store.setPaymentMethod("CREDIT_CARD", true, "admin"));
        assertThrows(ApiException.class, () -> store.updateMerchantSettings(Map.of(
                "STRIPE_PUBLIC_BASE_URL", "http://example.test"), "admin"));
        assertThrows(ApiException.class, () -> store.updateMerchantSettings(Map.of(
                "STRIPE_CURRENCY", "US"), "admin"));
    }

    @Test
    public void webhookAndRefund_errorBranches_areRejected() {
        Store store = store();
        assertThrows(ApiException.class,
                () -> store.processStripeWebhook("{}", "t=1,v1=bad"));
        assertEquals(true, store.confirmStripeWebhook(Map.of("type", "other"))
                .get("received"));
        assertThrows(ApiException.class, () -> store.confirmStripeWebhook(Map.of(
                "type", "checkout.session.completed",
                "data", Map.of("object", Map.of("metadata", Map.of())))));
        assertThrows(ApiException.class, () -> store.confirmStripeWebhook(Map.of(
                "type", "checkout.session.completed",
                "data", Map.of("object", Map.of(
                        "metadata", Map.of("order_id", "1", "restaurant_slug", "wrong"))))));
        assertThrows(ApiException.class, () -> store.requestRefund(999, 10, "Reason", "admin"));
        assertThrows(ApiException.class, () -> store.processRefund("missing", "APPROVE", "admin", ""));
        assertThrows(ApiException.class, () -> store.refundPayment(999, 10));
        assertThrows(ApiException.class, () -> store.processRefund("missing", "INVALID", "admin", ""));
        assertThrows(ApiException.class, () -> store.setStatus(999, "READY", "ADMIN"));
        assertThrows(ApiException.class, () -> store.getOrder(999,
                new Store.Session("admin", "ADMIN", System.currentTimeMillis() + 60_000)));
        assertThrows(ApiException.class, () -> store.confirmPayment(999, "PAID", "reference"));

        store.addMenu(Map.of("name", "Tea", "price", 100.0));
        Map<String, Object> order = store.createOrder(Map.of(
                "type", "PARCEL", "paymentMethod", "CASH",
                "items", List.of(Map.of("itemId", 1.0, "qty", 1.0))),
                new Store.Session("admin", "ADMIN", System.currentTimeMillis() + 60_000));
        int orderId = ((Number) order.get("id")).intValue();
        store.pay(orderId, 105);
        assertThrows(ApiException.class, () -> store.refundPayment(orderId, 0));
        assertThrows(ApiException.class, () -> store.refundPayment(orderId, 200));
    }

    private Store store() {
        Path file = folder.getRoot().toPath().resolve("tableturn.json");
        Store store = new Store("coverage", file, false);
        store.load();
        return store;
    }

    private Store.Session staffSession(Store store, String username, String password) {
        Map<String, Object> login = store.login(username, password, "127.0.0.1");
        return store.session(String.valueOf(login.get("token")));
    }

    private void assertThrows(Class<? extends Throwable> type, Runnable action) {
        try {
            action.run();
            fail("Expected " + type.getSimpleName());
        } catch (Throwable exception) {
            assertTrue(type.isInstance(exception));
        }
    }
}
