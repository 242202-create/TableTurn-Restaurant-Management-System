package tableturn;

import org.junit.Test;
import static org.junit.Assert.*;

public class CashPaymentStrategyTest {
    private Order order(double total) {
        Order o = new Order();
        o.paymentMethod = "CASH";
        o.paymentStatus = "UNPAID";
        o.status = "PENDING";
        o.total = total;
        return o;
    }

    @Test
    public void exactCashMarksOrderPaid() {
        CashPaymentStrategy strategy = new CashPaymentStrategy();
        Order o = order(250);
        strategy.settle(o, 250);
        assertEquals("PAID", o.paymentStatus);
        assertEquals(250, o.cashReceived, 0.001);
        assertEquals(0, o.change, 0.001);
    }

    @Test
    public void changeAndPaidAtAreCalculated() {
        CashPaymentStrategy strategy = new CashPaymentStrategy();
        Order o = order(250);
        strategy.settle(o, 300);
        assertEquals(50, o.change, 0.001);
        assertTrue(o.paidAt > 0);
    }

    @Test
    public void insufficientCashThrowsValidationException() {
        try {
            new CashPaymentStrategy().settle(order(250), 249);
            fail("Expected ValidationException");
        } catch (ValidationException e) {
            assertEquals(400, e.code);
        }
    }

    @Test
    public void cancelledOrPaidOrderCannotBeSettledAgain() {
        CashPaymentStrategy strategy = new CashPaymentStrategy();
        Order cancelled = order(250);
        cancelled.status = "CANCELLED";
        try {
            strategy.settle(cancelled, 250);
            fail("Expected ValidationException");
        } catch (ValidationException e) {
            assertEquals(400, e.code);
        }

        Order paid = order(250);
        paid.paymentStatus = "PAID";
        try {
            strategy.settle(paid, 250);
            fail("Expected ValidationException");
        } catch (ValidationException e) {
            assertEquals(400, e.code);
        }
    }
}
