package tableturn;

/** Calculates server-side order subtotal, tax and total values. */
public final class BillCalculator {
    private final double taxPercent;

    /**
     * Creates a bill calculator for an order tax rate.
     *
     * @param taxPercent tax percentage; must be from zero through 100
     */
    public BillCalculator(double taxPercent) {
        if (!Double.isFinite(taxPercent) || taxPercent < 0 || taxPercent > 100)
            throw new ValidationException("Tax percentage must be from 0 to 100");
        this.taxPercent = taxPercent;
    }

    /**
     * Calculates one bill from a unit price and quantity.
     *
     * @param unitPrice unit price
     * @param quantity quantity from 1 through 50
     * @return rounded subtotal, tax and total
     */
    public Bill calculate(double unitPrice, int quantity) {
        if (!Double.isFinite(unitPrice) || unitPrice < 0)
            throw new ValidationException("Price must be a finite non-negative value");
        if (quantity < 1 || quantity > 50)
            throw new ValidationException("Quantity must be from 1 to 50");
        double subtotal = round(unitPrice * quantity);
        double tax = round(subtotal * taxPercent / 100.0);
        return new Bill(subtotal, tax, round(subtotal + tax));
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    /** Immutable server-calculated bill values. */
    public record Bill(double subtotal, double tax, double total) {}
}
