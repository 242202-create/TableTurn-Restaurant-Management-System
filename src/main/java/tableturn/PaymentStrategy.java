package tableturn;

/** Strategy contract for order payment settlement behavior. */
public interface PaymentStrategy {
    /**
     * Returns whether this strategy can settle the supplied order.
     *
     * @param order order to settle
     * @return true if settlement is supported
     */
    boolean supports(Order order);

    /**
     * Settles or records an order payment.
     *
     * @param order order to update
     * @param amount received or submitted amount
     * @return updated order
     */
    Order settle(Order order, double amount);
}
