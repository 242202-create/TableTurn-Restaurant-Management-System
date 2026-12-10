package tableturn;

import java.util.*;

/** A customer order: status tracking (Feature 4) + bill and cash payment (Feature 6). */
public class Order {
    public int id, customerId;               // customerId = account that placed the order
    public String type = "DINE_IN";          // DINE_IN or PARCEL
    public String table = "";
    public String customerName = "", phone = "", note = "";
    public String status = "PENDING";        // PENDING, PREPARING, READY, COMPLETED, CANCELLED
    public String paymentStatus = "UNPAID";  // UNPAID, PAID
    public String paymentMethod = "CASH";
    public String paymentReference = "";
    public int stripeCheckoutAttempt;
    public double refundedAmount = 0;
    public List<OrderItem> items = new ArrayList<>();
    public long createdAt, updatedAt, paidAt;
    public double subtotal, taxPercent, tax, total, cashReceived, change;
    public int etaMinutes;                   // estimated preparation time (minutes) when the order was placed / last updated by staff
    public long readyBy;                     // estimated ready time (epoch millis)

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

    public Map<String, Object> toStorage() {
        Map<String, Object> m = toMap();
        m.put("stripeCheckoutAttempt", stripeCheckoutAttempt);
        return m;
    }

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
