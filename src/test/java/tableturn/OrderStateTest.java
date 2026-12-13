package tableturn;

import org.junit.Test;
import static org.junit.Assert.*;

public class OrderStateTest {
    @Test
    public void transition_legalKitchenSteps_succeeds() {
        assertTrue(OrderState.PENDING.canTransitionTo(OrderState.ACCEPTED));
        assertTrue(OrderState.ACCEPTED.canTransitionTo(OrderState.PREPARING));
        assertTrue(OrderState.PREPARING.canTransitionTo(OrderState.READY));
        assertTrue(OrderState.READY.canTransitionTo(OrderState.COMPLETED));
    }

    @Test
    public void transition_illegalStep_throws() {
        assertFalse(OrderState.PENDING.canTransitionTo(OrderState.COMPLETED));
        assertFalse(OrderState.COMPLETED.canTransitionTo(OrderState.PENDING));
    }

    @Test
    public void cancel_afterPreparationStarted_throws() {
        assertTrue(OrderState.PENDING.canTransitionTo(OrderState.CANCELLED));
        assertFalse(OrderState.PREPARING.canTransitionTo(OrderState.CANCELLED));
    }

    @Test
    public void parse_unknownStatus_throws() {
        try {
            OrderState.from("UNKNOWN");
            fail("Expected ValidationException");
        } catch (ValidationException e) {
            assertEquals(400, e.code);
        }
    }
}
