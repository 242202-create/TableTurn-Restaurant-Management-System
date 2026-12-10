package tableturn;

/** Formal order-state transition rules for the kitchen workflow. */
public enum OrderState {
    PENDING,
    ACCEPTED,
    PREPARING,
    READY,
    COMPLETED,
    CANCELLED;

    /**
     * Tests whether this state can move directly to the requested state.
     *
     * @param next requested next state
     * @return true only for a legal state transition
     */
    public boolean canTransitionTo(OrderState next) {
        if (next == CANCELLED) return this == PENDING;
        return switch (this) {
            case PENDING -> next == ACCEPTED;
            case ACCEPTED -> next == PREPARING;
            case PREPARING -> next == READY;
            case READY -> next == COMPLETED;
            case COMPLETED, CANCELLED -> false;
        };
    }

    /**
     * Converts a persisted or API status to an order state.
     *
     * @param value status string
     * @return matching state
     * @throws ValidationException if the status is unknown
     */
    public static OrderState from(String value) {
        try {
            return value == null ? PENDING : valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Unknown order status: " + value);
        }
    }
}
