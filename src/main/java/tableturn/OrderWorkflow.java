package tableturn;

/**
 * Applies order workflow rules independently of persistence and HTTP concerns.
 */
final class OrderWorkflow {
    private OrderWorkflow() {
    }

    /**
     * Applies a validated staff transition to an order.
     *
     * @param order order to update
     * @param requestedStatus requested status
     * @param role authenticated staff role
     * @param now transition timestamp
     * @throws ApiException when the actor or transition is invalid
     */
    static void apply(Order order, String requestedStatus, String role, long now) {
        if (order == null) {
            throw new ApiException(404, "Order not found");
        }
        String next = requestedStatus == null ? "" : requestedStatus.trim().toUpperCase();
        if ("CANCELLED".equals(next)) {
            if (!"ADMIN".equals(role)) {
                throw new ApiException(403, "Only admin can cancel an order");
            }
            if (!"PENDING".equals(order.status)) {
                throw new ApiException(400, "Only pending orders can be cancelled");
            }
            if ("PAID".equals(order.paymentStatus)) {
                throw new ApiException(400, "A paid order cannot be cancelled");
            }
        } else {
            OrderState current = OrderState.from(order.status);
            OrderState requested = OrderState.from(next);
            if (!current.canTransitionTo(requested)) {
                throw new ApiException(400,
                        "Order is " + order.status + "; it cannot move to " + next);
            }
            if ("COMPLETED".equals(next) && "PARCEL".equals(order.type)
                    && !"PAID".equals(order.paymentStatus)) {
                throw new ApiException(400,
                        "Parcel cannot be marked picked up until its payment is confirmed.");
            }
        }
        order.status = next;
        order.updatedAt = now;
    }
}
