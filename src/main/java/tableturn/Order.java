package tableturn;

import java.util.*;

/** A customer order: status tracking (Feature 4) + bill and cash payment (Feature 6). */
public class Order {
    /** Unique order identifier. */
    int id;
    /** Customer account identifier, or zero for staff-entered walk-ins. */
    int customerId;
    /** Fulfilment type: DINE_IN or PARCEL. */
    String type = "DINE_IN";
    /** Dine-in table number, if applicable. */
    String table = "";
    /** Name captured for the order. */
    String customerName = "";
    /** Contact number captured for the order. */
    String phone = "";
    /** Customer note attached to the order. */
    String note = "";
    /** Current order workflow state. */
    String status = "PENDING";
    /** Current payment state. */
    String paymentStatus = "UNPAID";
    /** Selected payment method. */
    String paymentMethod = "CASH";
    /** Reference supplied for an external payment. */
    String paymentReference = "";
    /** Monotonic identifier for Stripe checkout attempts. */
    int stripeCheckoutAttempt;
    /** Total amount refunded to date. */
    double refundedAmount = 0;
    /** Ordered item snapshots. */
    List<OrderItem> items = new ArrayList<>();
    /** Creation, last-update, and payment timestamps in epoch milliseconds. */
    long createdAt, updatedAt, paidAt;
    /** Server-calculated subtotal, tax rate, tax, total, cash received, and change. */
    double subtotal, taxPercent, tax, total, cashReceived, change;
    /** Estimated preparation time in minutes. */
    int etaMinutes;
    /** Estimated ready time in epoch milliseconds. */
    long readyBy;

    /**
     * Checks the invariant that every persisted order has a valid identifier,
     * bill, workflow state, and at least one item.
     *
     * @throws ValidationException when the order is internally inconsistent
     */
    void validateInvariants() {
        if (id < 1) throw new ValidationException("Order identifier must be positive");
        if (items.isEmpty()) throw new ValidationException("An order must contain at least one item");
        if (!Double.isFinite(subtotal) || subtotal < 0
                || !Double.isFinite(total) || total < subtotal)
            throw new ValidationException("Order totals must be finite and consistent");
        if (createdAt < 0 || readyBy < createdAt)
            throw new ValidationException("Order ready time cannot precede creation time");
        OrderState.from(status);
        if (!"UNPAID".equals(paymentStatus) && !"PENDING".equals(paymentStatus)
                && !"PAID".equals(paymentStatus))
            throw new ValidationException("Unknown payment status: " + paymentStatus);
    }

    /**
     * Returns the API representation of this order.
     *
     * @return serializable order fields and line items
     */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("customerId", customerId);
        m.put("type", type);
        m.put("table", table);
        m.put("customerName", customerName);
        m.put("phone", phone);
        m.put("note", note);
        m.put("status", status);
        m.put("paymentStatus", paymentStatus);
        m.put("paymentMethod", paymentMethod);
        m.put("paymentReference", paymentReference);
        m.put("refundedAmount", refundedAmount);
        List<Object> li = new ArrayList<>();
        for (OrderItem i : items) li.add(i.toMap());
        m.put("items", li);
        m.put("createdAt", createdAt);
        m.put("updatedAt", updatedAt);
        m.put("paidAt", paidAt);
        m.put("subtotal", subtotal);
        m.put("taxPercent", taxPercent);
        m.put("tax", tax);
        m.put("total", total);
        m.put("cashReceived", cashReceived);
        m.put("change", change);
        m.put("etaMinutes", etaMinutes);
        m.put("readyBy", readyBy);
        return m;
    }

    /**
     * Returns the persistence representation including provider state.
     *
     * @return serializable order fields for the data file
     */
    public Map<String, Object> toStorage() {
        Map<String, Object> m = toMap();
        m.put("stripeCheckoutAttempt", stripeCheckoutAttempt);
        return m;
    }

    /**
     * Restores an order from API or persisted fields.
     *
     * @param m order data
     * @return restored order
     */
    @SuppressWarnings("unchecked")
    public static Order fromMap(Map<String, Object> m) {
        Order o = new Order();
        o.id = (int) Json.n0(m.get("id"));
        o.customerId = (int) Json.n0(m.get("customerId"));
        o.type = Json.s(m.get("type"));
        o.table = Json.s(m.get("table"));
        o.customerName = Json.s(m.get("customerName"));
        o.phone = Json.s(m.get("phone"));
        o.note = Json.s(m.get("note"));
        o.status = Json.s(m.get("status"));
        o.paymentStatus = Json.s(m.get("paymentStatus"));
        o.paymentMethod = Json.s(m.get("paymentMethod"));
        if (o.paymentMethod.isEmpty()) o.paymentMethod = "CASH";
        o.paymentReference = Json.s(m.get("paymentReference"));
        o.stripeCheckoutAttempt = (int) Json.n0(m.get("stripeCheckoutAttempt"));
        o.refundedAmount = Json.n0(m.get("refundedAmount"));
        Object li = m.get("items");
        if (li instanceof List) for (Object x : (List<?>) li) o.items.add(OrderItem.fromMap((Map<String, Object>) x));
        o.createdAt = (long) Json.n0(m.get("createdAt"));
        o.updatedAt = (long) Json.n0(m.get("updatedAt"));
        o.paidAt = (long) Json.n0(m.get("paidAt"));
        o.subtotal = Json.n0(m.get("subtotal"));
        o.taxPercent = Json.n0(m.get("taxPercent"));
        o.tax = Json.n0(m.get("tax"));
        o.total = Json.n0(m.get("total"));
        o.cashReceived = Json.n0(m.get("cashReceived"));
        o.change = Json.n0(m.get("change"));
        o.etaMinutes = (int) Json.n0(m.get("etaMinutes"));
        o.readyBy = (long) Json.n0(m.get("readyBy"));
        return o;
    }
}
