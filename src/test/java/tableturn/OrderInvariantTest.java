package tableturn;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

/**
 * Tests the invariants that protect an order from inconsistent state.
 */
public class OrderInvariantTest {
    @Test
    public void validateInvariants_readyBeforeCreation_throws() {
        Order order = validOrder();
        order.readyBy = order.createdAt - 1;

        try {
            order.validateInvariants();
            fail("Expected ValidationException");
        } catch (ValidationException exception) {
            assertEquals(400, exception.code);
        }
    }

    private Order validOrder() {
        Order order = new Order();
        order.id = 1001;
        order.status = "PENDING";
        order.paymentStatus = "UNPAID";
        order.subtotal = 100;
        order.total = 105;
        order.createdAt = 1_000;
        order.readyBy = 2_000;
        OrderItem item = new OrderItem();
        item.itemId = 1;
        item.name = "Pizza";
        item.price = 100;
        item.qty = 1;
        order.items.add(item);
        return order;
    }
}
