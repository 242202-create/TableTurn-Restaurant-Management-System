package tableturn;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class DomainSerializationTest {
    @Test
    public void customerStorageRetainsCredentialsButPublicViewDoesNotExposeThem() {
        Customer customer = new Customer();
        customer.id = 12;
        customer.name = "Ayesha";
        customer.phone = "03001234567";
        customer.salt = "private-salt";
        customer.hash = "private-hash";
        customer.createdAt = 123456L;

        Map<String, Object> publicData = customer.toMap();
        Map<String, Object> storedData = customer.toStorage();
        Customer restored = Customer.fromMap(storedData);

        assertFalse(publicData.containsKey("salt"));
        assertFalse(publicData.containsKey("hash"));
        assertEquals("private-salt", storedData.get("salt"));
        assertEquals("private-hash", restored.hash);
        assertEquals(12, restored.id);
        assertEquals("Ayesha", restored.name);
    }

    @Test
    public void orderItemRoundTripsAndCalculatesRoundedLineTotal() {
        OrderItem item = new OrderItem();
        item.itemId = 7;
        item.name = "Tea";
        item.price = 19.995;
        item.qty = 1;

        Map<String, Object> data = item.toMap();
        OrderItem restored = OrderItem.fromMap(data);

        assertEquals(20.0, (Double) data.get("lineTotal"), 0.001);
        assertEquals(item.itemId, restored.itemId);
        assertEquals(item.name, restored.name);
        assertEquals(item.qty, restored.qty);
    }

    @Test
    public void orderStoragePreservesCheckoutAttemptAndMapsLegacyPaymentMethod() {
        Order order = new Order();
        order.id = 1001;
        order.customerId = 3;
        order.type = "PARCEL";
        order.customerName = "Ayesha";
        order.status = "READY";
        order.paymentStatus = "PENDING";
        order.paymentMethod = "";
        order.stripeCheckoutAttempt = 2;
        order.items.add(OrderItem.fromMap(Map.of(
                "itemId", 7.0, "name", "Tea", "price", 20.0, "qty", 1.0)));

        Map<String, Object> data = order.toStorage();
        Order restored = Order.fromMap(data);

        assertEquals(2, data.get("stripeCheckoutAttempt"));
        assertFalse(order.toMap().containsKey("stripeCheckoutAttempt"));
        assertEquals("CASH", restored.paymentMethod);
        assertEquals("READY", restored.status);
        assertEquals(1, restored.items.size());
    }

    @Test
    public void orderFromMapDefaultsMissingValuesAndAcceptsStoredItemLists() {
        Map<String, Object> legacy = new LinkedHashMap<>();
        legacy.put("id", 1002.0);
        legacy.put("items", List.of(Map.of(
                "itemId", 2.0, "name", "Rice", "price", 50.0, "qty", 1.0)));

        Order restored = Order.fromMap(legacy);

        assertEquals(1002, restored.id);
        assertEquals("CASH", restored.paymentMethod);
        assertEquals(1, restored.items.size());
        assertEquals(50.0, restored.items.get(0).price, 0.001);
    }
}
