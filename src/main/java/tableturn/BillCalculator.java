package tableturn;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Calculates server-side order subtotal, tax and total values.
*
* <p>Invariant: the tax percentage is finite and in the inclusive range 0-100.
* Postcondition: every returned bill value is finite and total equals subtotal
* plus tax after two-decimal half-up rounding.</p> */
public final class BillCalculator {
    private final double taxPercent;

    /**
     * Creates a bill calculator for an order tax rate.
     *
     * @param taxPercent tax percentage; must be from zero through 100
     * @throws ValidationException when the tax percentage is non-finite or out of range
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
     * @return subtotal, tax and total, each rounded half-up to two decimal places
     * @throws ValidationException when the price is negative/non-finite or quantity is outside 1-50
     */
    public Bill calculate(double unitPrice, int quantity) {
        // Precondition checks are intentionally performed before any calculation.
        if (!Double.isFinite(unitPrice) || unitPrice < 0)
            throw new ValidationException("Price must be a finite non-negative value");
        if (quantity < 1 || quantity > 50)
            throw new ValidationException("Quantity must be from 1 to 50");
        BigDecimal subtotal = Money.product(unitPrice, quantity);
        BigDecimal tax = subtotal.multiply(BigDecimal.valueOf(taxPercent))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        Bill bill = new Bill(subtotal.doubleValue(), tax.doubleValue(), subtotal.add(tax).doubleValue());
        if (!Double.isFinite(bill.subtotal()) || !Double.isFinite(bill.tax())
                || !Double.isFinite(bill.total()) || bill.total() < bill.subtotal())
            throw new ValidationException("Calculated bill violates its invariant");
        return bill;
    }

    /** Immutable server-calculated bill values. */
    public record Bill(double subtotal, double tax, double total) {}
}
