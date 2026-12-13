package tableturn;

/** Strategy implementation for cash settlement. */
public final class CashPaymentStrategy implements PaymentStrategy {
    private static final double MAX_CASH_AMOUNT = 10_000_000;
    private static final double MONEY_TOLERANCE = 0.0001;
    private static final double CENTS_FACTOR = 100.0;

    /** {@inheritDoc} */
    @Override
    public boolean supports(Order order) {
        return order != null && "CASH".equals(order.paymentMethod);
    }

    /**
     * Settles an unpaid cash order and records any change due.
     *
     * @param order order to settle
     * @param amount cash received from the customer
     * @return the updated order
     * @throws ValidationException when the order or payment amount is invalid
     */
    @Override
    public Order settle(Order order, double amount) {
        if (order == null) throw new ValidationException("Order is required");
        if (order.status.equals("CANCELLED")) throw new ValidationException("This order is cancelled");
        if (order.paymentStatus.equals("PAID")) throw new ValidationException("This bill is already paid");
        if (!supports(order)) throw new ValidationException("Use the selected payment method to settle this order");
        if (Double.isNaN(amount) || amount > MAX_CASH_AMOUNT)
            throw new ValidationException("Enter the cash amount received");
        if (amount + MONEY_TOLERANCE < order.total)
            throw new ValidationException("Cash received is less than the bill total");
        order.cashReceived = Math.round(amount * CENTS_FACTOR) / CENTS_FACTOR;
        order.change = Math.round((amount - order.total) * CENTS_FACTOR) / CENTS_FACTOR;
        order.paymentStatus = "PAID";
        order.paidAt = order.updatedAt = System.currentTimeMillis();
        return order;
    }
}
