package tableturn;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Tests order workflow authorization and transition rules.
 */
public class OrderWorkflowTest {
    @Test
    public void appliesAllowedTransitionAndUpdatesTimestamp() {
        Order order = order();

        OrderWorkflow.apply(order, "accepted", "ADMIN", 1234);

        assertEquals("ACCEPTED", order.status);
        assertEquals(1234, order.updatedAt);
    }

    @Test
    public void rejectsCancellationByNonAdmin() {
        assertApiException(() -> OrderWorkflow.apply(order(), "CANCELLED", "KITCHEN", 1), 403);
    }

    @Test
    public void rejectsParcelCompletionBeforePayment() {
        Order order = order();
        order.status = "READY";

        assertApiException(() -> OrderWorkflow.apply(order(), "COMPLETED", "KITCHEN", 1), 400);
    }

    private Order order() {
        Order order = new Order();
        order.status = "PENDING";
        order.paymentStatus = "UNPAID";
        order.type = "PARCEL";
        return order;
    }

    private void assertApiException(Runnable action, int code) {
        try {
            action.run();
            fail("Expected ApiException");
        } catch (ApiException exception) {
            assertTrue(exception.code == code);
        }
    }
}
