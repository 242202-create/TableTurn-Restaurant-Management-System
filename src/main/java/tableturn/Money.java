package tableturn;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Decimal arithmetic helpers for monetary values. */
final class Money {
    private static final int SCALE = 2;

    private Money() {}

    static BigDecimal product(double unitPrice, int quantity) {
        return BigDecimal.valueOf(unitPrice)
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(SCALE, RoundingMode.HALF_UP);
    }

    static BigDecimal round(double amount) {
        return BigDecimal.valueOf(amount).setScale(SCALE, RoundingMode.HALF_UP);
    }
}
