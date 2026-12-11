package tableturn;

/**
 * Creates payment strategies for a payment method.
 */
final class PaymentStrategyFactory {
    private PaymentStrategyFactory() {
    }

    /**
     * Returns the strategy for a supported payment method.
     *
     * @param method normalized payment method
     * @return matching strategy
     * @throws ValidationException when no strategy is registered
     */
    static PaymentStrategy create(String method) {
        if ("CASH".equals(method)) return new CashPaymentStrategy();
        throw new ValidationException("No payment strategy is available for " + method);
    }
}
