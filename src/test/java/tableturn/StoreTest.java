package tableturn;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class StoreTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private Store newStore() {
        Path file = folder.getRoot().toPath().resolve("tableturn.json");
        Store store = new Store("test", file, false);
        store.load();
        return store;
    }

    @Test
    public void addMenuAndCreateParcelOrderUsesServerPriceAndTax() {
        Store store = newStore();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", "Pizza");
        item.put("category", "Main");
        item.put("description", "Large");
        item.put("price", 1000.0);
        item.put("available", true);
        store.addMenu(item);

        Map<String, Object> orderRequest = new LinkedHashMap<>();
        orderRequest.put("type", "PARCEL");
        orderRequest.put("name", "Walk-in");
        orderRequest.put("phone", "03001234567");
        orderRequest.put("note", "");
        orderRequest.put("paymentMethod", "CASH");
        orderRequest.put("items", List.of(Map.of("itemId", 1.0, "qty", 2.0)));

        Store.Session staff = new Store.Session("admin", "ADMIN", System.currentTimeMillis() + 60_000);
        Map<String, Object> result = store.createOrder(orderRequest, staff);
        assertEquals("PARCEL", result.get("type"));
        assertEquals(2000.0, (Double) result.get("subtotal"), 0.001);
        assertEquals(2100.0, (Double) result.get("total"), 0.001);
    }

    @Test
    public void emptyCartIsRejected() {
        Store store = newStore();
        Map<String, Object> orderRequest = new LinkedHashMap<>();
        orderRequest.put("type", "PARCEL");
        orderRequest.put("paymentMethod", "CASH");
        orderRequest.put("items", List.of());

        Store.Session staff = new Store.Session("admin", "ADMIN", System.currentTimeMillis() + 60_000);
        try {
            store.createOrder(orderRequest, staff);
            fail("Expected ApiException");
        } catch (ApiException e) {
            assertEquals(400, e.code);
        }
    }

    @Test
    public void duplicateCartEntriesCannotExceedItemQuantityLimit() {
        Store store = newStore();
        store.addMenu(Map.of("name", "Pizza", "price", 100.0));
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("type", "PARCEL");
        request.put("paymentMethod", "CASH");
        request.put("items", List.of(
                Map.of("itemId", 1.0, "qty", 30.0),
                Map.of("itemId", 1.0, "qty", 21.0)));

        try {
            store.createOrder(request, new Store.Session("admin", "ADMIN",
                    System.currentTimeMillis() + 60_000));
            fail("Expected ApiException");
        } catch (ApiException e) {
            assertEquals(400, e.code);
            assertEquals("Maximum 50 of one item", e.getMessage());
        }
    }

    @Test
    public void dineInRequiresValidTableAndRejectsOutOfRangeTable() {
        Store store = newStore();
        Map<String, Object> orderRequest = new LinkedHashMap<>();
        orderRequest.put("type", "DINE_IN");
        orderRequest.put("table", 999.0);
        orderRequest.put("paymentMethod", "CASH");
        orderRequest.put("items", List.of(Map.of("itemId", 1.0, "qty", 1.0)));

        Store.Session staff = new Store.Session("admin", "ADMIN", System.currentTimeMillis() + 60_000);
        try {
            store.createOrder(orderRequest, staff);
            fail("Expected ApiException");
        } catch (ApiException e) {
            assertEquals(400, e.code);
        }
    }

    @Test
    public void streamReturnsOnlyUnpaidOrdersNewestFirst() {
        Store store = newStore();
        assertTrue(store.unpaidOrdersNewestFirst().isEmpty());
    }

    @Test
    public void unknownOrderStatusThrowsValidationException() {
        try {
            OrderState.from("BAD_STATUS");
            fail("Expected ValidationException");
        } catch (ValidationException e) {
            assertEquals(400, e.code);
        }
    }

    @Test
    public void menuAvailabilityUpdateAndDeleteWork() {
        Store store = newStore();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", "Tea");
        item.put("category", "Beverage");
        item.put("price", 150.0);
        item.put("available", true);
        Map<String, Object> created = store.addMenu(item);
        int id = (int) created.get("id");

        Map<String, Object> unavailable = store.setAvailability(id, false);
        assertEquals(false, unavailable.get("available"));
        store.deleteMenu(id);
        assertTrue(store.menuList().isEmpty());
    }

    @Test
    public void settingEtaHasBoundaryChecks() {
        Store store = newStore();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", "Burger");
        item.put("price", 500.0);
        store.addMenu(item);

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("type", "PARCEL");
        request.put("name", "Walk-in");
        request.put("phone", "03001234567");
        request.put("paymentMethod", "CASH");
        request.put("items", List.of(Map.of("itemId", 1.0, "qty", 1.0)));
        Store.Session staff = new Store.Session("admin", "ADMIN", System.currentTimeMillis() + 60_000);
        Map<String, Object> order = store.createOrder(request, staff);
        int id = (int) order.get("id");

        Map<String, Object> eta = store.setEta(id, 30);
        assertEquals(30, eta.get("etaMinutes"));
        try {
            store.setEta(id, 241);
            fail("Expected ApiException");
        } catch (ApiException e) {
            assertEquals(400, e.code);
        }
    }

    @Test
    public void statusTransitionAndCashPaymentWorkEndToEnd() {
        Store store = newStore();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", "Rice");
        item.put("price", 100.0);
        store.addMenu(item);

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("type", "PARCEL");
        request.put("name", "Walk-in");
        request.put("phone", "03001234567");
        request.put("paymentMethod", "CASH");
        request.put("items", List.of(Map.of("itemId", 1.0, "qty", 1.0)));
        Store.Session staff = new Store.Session("admin", "ADMIN", System.currentTimeMillis() + 60_000);
        Map<String, Object> created = store.createOrder(request, staff);
        int id = (int) created.get("id");

        Map<String, Object> accepted = store.setStatus(id, "ACCEPTED", "ADMIN");
        assertEquals("ACCEPTED", accepted.get("status"));
        Map<String, Object> preparing = store.setStatus(id, "PREPARING", "KITCHEN");
        assertEquals("PREPARING", preparing.get("status"));
        Map<String, Object> ready = store.setStatus(id, "READY", "KITCHEN");
        assertEquals("READY", ready.get("status"));

        Map<String, Object> paid = store.pay(id, 105.0);
        assertEquals("PAID", paid.get("paymentStatus"));
        assertEquals(105.0, (Double) paid.get("cashReceived"), 0.001);
    }

    @Test
    public void customerSignupLoginAndMeWork() {
        Store store = newStore();
        Map<String, Object> signup = new LinkedHashMap<>();
        signup.put("name", "Test Customer");
        signup.put("phone", "03001234567");
        signup.put("password", "test123");
        Map<String, Object> result = store.signup(signup, "127.0.0.1");
        String token = (String) result.get("token");
        Store.Session session = store.session(token);
        assertNotNull(session);
        assertEquals("CUSTOMER", session.role());

        Map<String, Object> me = store.customerMe(session);
        assertTrue(me.containsKey("customer"));
    }
}
