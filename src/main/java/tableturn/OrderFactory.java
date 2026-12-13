package tableturn;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Creates validated orders from API input and server-owned menu data.
 */
final class OrderFactory {
    private OrderFactory() {
    }

    /**
     * Creates one order without trusting browser-supplied prices or totals.
     *
     * @param input customer or staff order input
     * @param customer authenticated customer, or {@code null} for a staff order
     * @param staff whether the actor is staff
     * @param restaurantOpen whether the restaurant accepts orders
     * @param tables configured table count
     * @param paymentMethods enabled payment methods
     * @param paymentConfigured callback that verifies provider configuration
     * @param tableKeyValid callback that verifies a customer table key
     * @param taxPercent configured tax percentage
     * @param menu server-owned menu
     * @param id newly allocated order identifier
     * @param now creation timestamp
     * @param etaMinutes estimated preparation time
     * @return validated order whose bill is calculated from server data
     * @throws ApiException when an order precondition is invalid
     */
    static Order create(Map<String, Object> input, Customer customer, boolean staff,
            boolean restaurantOpen, int tables, Map<String, Boolean> paymentMethods,
            PaymentConfigured paymentConfigured, TableKeyValid tableKeyValid,
            double taxPercent, List<MenuItem> menu, int id, long now, int etaMinutes) {
        if (!restaurantOpen)
            throw new ApiException(400, "The restaurant is currently closed and is not accepting orders");

        String type = Json.s(input.get("type")).toUpperCase();
        if (!type.equals("DINE_IN") && !type.equals("PARCEL"))
            throw new ApiException(400, "Order type must be DINE_IN or PARCEL");

        Order order = new Order();
        order.type = type;
        order.customerId = customer != null ? customer.id : 0;
        if (type.equals("DINE_IN")) {
            double table = Json.n(input.get("table"));
            boolean valid = staff
                    ? table >= 1 && table <= tables && table == Math.floor(table)
                    : tableKeyValid.isValid(table, Json.s(input.get("tableKey")));
            if (!valid)
                throw new ApiException(400, staff
                        ? "Choose a valid table number (1-" + tables + ")"
                        : "Dine-in orders need the QR code on your table. Please scan it, or order a parcel.");
            order.table = String.valueOf((int) table);
        }

        if (customer != null) {
            order.customerName = customer.name;
            order.phone = customer.phone;
        } else {
            order.customerName = clean(input.get("name"), 40);
            order.phone = clean(input.get("phone"), 20);
            if (order.customerName.isEmpty()) order.customerName = "Walk-in";
        }
        order.note = clean(input.get("note"), 200);
        order.paymentMethod = Json.s(input.get("paymentMethod")).trim().toUpperCase();
        if (staff && order.paymentMethod.isEmpty()) order.paymentMethod = "CASH";
        if (order.paymentMethod.equals("CARD")) order.paymentMethod = "CREDIT_CARD";
        if (!paymentMethods.containsKey(order.paymentMethod)
                || !paymentMethods.get(order.paymentMethod)
                || !paymentConfigured.isConfigured(order.paymentMethod))
            throw new ApiException(400, "This payment method is currently unavailable");
        order.paymentStatus = order.paymentMethod.equals("CASH") ? "UNPAID" : "PENDING";

        Map<Integer, Integer> quantities = parseQuantities(input.get("items"));
        BigDecimal subtotal = BigDecimal.ZERO;
        for (Map.Entry<Integer, Integer> entry : quantities.entrySet()) {
            MenuItem menuItem = findMenu(menu, entry.getKey());
            if (menuItem == null)
                throw new ApiException(400, "An item in your cart is no longer on the menu");
            if (!menuItem.available)
                throw new ApiException(400, menuItem.name + " is sold out");
            OrderItem item = new OrderItem();
            item.itemId = menuItem.id;
            item.name = menuItem.name;
            item.price = menuItem.price;
            item.qty = entry.getValue();
            order.items.add(item);
            subtotal = subtotal.add(Money.product(menuItem.price, entry.getValue()));
        }

        BillCalculator.Bill bill = new BillCalculator(taxPercent).calculate(subtotal.doubleValue(), 1);
        order.subtotal = bill.subtotal();
        order.taxPercent = taxPercent;
        order.tax = bill.tax();
        order.total = bill.total();
        order.id = id;
        order.createdAt = now;
        order.updatedAt = now;
        order.etaMinutes = etaMinutes;
        order.readyBy = now + etaMinutes * 60_000L;
        order.validateInvariants();
        return order;
    }

    private static Map<Integer, Integer> parseQuantities(Object raw) {
        if (!(raw instanceof List) || ((List<?>) raw).isEmpty())
            throw new ApiException(400, "Your cart is empty");
        Map<Integer, Integer> quantities = new LinkedHashMap<>();
        for (Object entry : (List<?>) raw) {
            if (!(entry instanceof Map))
                throw new ApiException(400, "Invalid items");
            Map<?, ?> item = (Map<?, ?>) entry;
            double id = Json.n(item.get("itemId"));
            double quantity = Json.n(item.get("qty"));
            if (!(id >= 1 && id <= Integer.MAX_VALUE) || id != Math.floor(id)
                    || !(quantity >= 1 && quantity <= 50) || quantity != Math.floor(quantity))
                throw new ApiException(400, "Invalid item or quantity (quantity must be 1-50)");
            int total = quantities.merge((int) id, (int) quantity, Integer::sum);
            if (total > 50)
                throw new ApiException(400, "Maximum 50 of one item");
        }
        if (quantities.size() > 40)
            throw new ApiException(400, "Too many different items in one order");
        return quantities;
    }

    private static MenuItem findMenu(List<MenuItem> menu, int id) {
        for (MenuItem item : menu)
            if (item.id == id) return item;
        return null;
    }

    private static String clean(Object value, int max) {
        String text = Json.s(value).replaceAll("\\p{Cntrl}", " ").trim();
        return text.length() > max ? text.substring(0, max) : text;
    }

    @FunctionalInterface
    interface PaymentConfigured {
        boolean isConfigured(String method);
    }

    @FunctionalInterface
    interface TableKeyValid {
        boolean isValid(double table, String key);
    }
}
