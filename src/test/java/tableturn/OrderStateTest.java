package tableturn;

import org.junit.Test;
import static org.junit.Assert.*;

public class OrderStateTest {
    @Test
    public void acceptsLegalKitchenTransitions() {
        assertTrue(OrderState.PENDING.canTransitionTo(OrderState.ACCEPTED));
        assertTrue(OrderState.ACCEPTED.canTransitionTo(OrderState.PREPARING));
        assertTrue(OrderState.PREPARING.canTransitionTo(OrderState.READY));
        assertTrue(OrderState.READY.canTransitionTo(OrderState.COMPLETED));
    }

    @Test
    public void rejectsIllegalTransition() {
        assertFalse(OrderState.PENDING.canTransitionTo(OrderState.COMPLETED));
        assertFalse(OrderState.COMPLETED.canTransitionTo(OrderState.PENDING));
    }

    @Test
    public void pendingOrderCanOnlyBeCancelledBeforePreparation() {
        assertTrue(OrderState.PENDING.canTransitionTo(OrderState.CANCELLED));
        assertFalse(OrderState.PREPARING.canTransitionTo(OrderState.CANCELLED));
    }

    @Test
    public void unknownStatusThrowsValidationException() {
        try {
            OrderState.from("UNKNOWN");
            fail("Expected ValidationException");
        } catch (ValidationException e) {
            assertEquals(400, e.code);
        }
    }
}
