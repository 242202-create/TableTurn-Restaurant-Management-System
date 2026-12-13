package tableturn;

import org.junit.Test;
import static org.junit.Assert.*;

public class BillCalculatorTest {
    @Test
    public void calculate_validItems_returnsSubtotalTaxAndTotal() {
        BillCalculator calculator = new BillCalculator(5);
        BillCalculator.Bill bill = calculator.calculate(1000, 2);
        assertEquals(2000, bill.subtotal(), 0.001);
        assertEquals(100, bill.tax(), 0.001);
        assertEquals(2100, bill.total(), 0.001);
    }

    @Test
    public void calculate_halfCents_roundsDecimally() {
        BillCalculator.Bill bill = new BillCalculator(5).calculate(19.995, 1);

        assertEquals(20.00, bill.subtotal(), 0.001);
        assertEquals(1.00, bill.tax(), 0.001);
        assertEquals(21.00, bill.total(), 0.001);
    }

    @Test
    public void calculate_negativeOrNonFinite_throws() {
        BillCalculator calculator = new BillCalculator(5);
        try {
            calculator.calculate(-1, 1);
            fail("Expected ValidationException");
        } catch (ValidationException e) {
            assertEquals(400, e.code);
        }

        try {
            calculator.calculate(Double.NaN, 1);
            fail("Expected ValidationException");
        } catch (ValidationException e) {
            assertEquals(400, e.code);
        }
    }

    @Test
    public void calculate_quantityOutsideLimit_throws() {
        BillCalculator calculator = new BillCalculator(5);
        try {
            calculator.calculate(100, 51);
            fail("Expected ValidationException");
        } catch (ValidationException e) {
            assertEquals(400, e.code);
        }
    }
}
