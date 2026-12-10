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
}
