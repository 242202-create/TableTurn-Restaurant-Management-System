package tableturn;

import java.util.*;

/** A line inside an order. Name and price are copied (snapshot) so old bills never change. */
public class OrderItem {
    public int itemId, qty;
    public String name = "";
    public double price;

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("itemId", itemId);
        m.put("name", name);
        m.put("price", price);
        m.put("qty", qty);
        m.put("lineTotal", Math.round(price * qty * 100) / 100.0);
        return m;
    }

    public static OrderItem fromMap(Map<String, Object> m) {
        OrderItem x = new OrderItem();
        x.itemId = (int) Json.n0(m.get("itemId"));
        x.name = Json.s(m.get("name"));
        x.price = Json.n0(m.get("price"));
        x.qty = (int) Json.n0(m.get("qty"));
        return x;
    }
}
