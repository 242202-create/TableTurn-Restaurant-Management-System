package tableturn;

import java.util.*;

/** A line inside an order. Name and price are copied (snapshot) so old bills never change. */
public class OrderItem {
    /** Menu item identifier at the time the order was placed. */
    int itemId, qty;
    /** Name copied from the menu when the order was placed. */
    String name = "";
    /** Unit price copied from the menu when the order was placed. */
    double price;

    /**
     * Returns this line item with its rounded line total.
     *
     * @return serializable line item
     */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("itemId", itemId);
        m.put("name", name);
        m.put("price", price);
        m.put("qty", qty);
        m.put("lineTotal", Money.product(price, qty).doubleValue());
        return m;
    }

    /**
     * Restores a line item from stored order data.
     *
     * @param m line item fields
     * @return restored line item
     */
    public static OrderItem fromMap(Map<String, Object> m) {
        OrderItem x = new OrderItem();
        x.itemId = (int) Json.n0(m.get("itemId"));
        x.name = Json.s(m.get("name"));
        x.price = Json.n0(m.get("price"));
        x.qty = (int) Json.n0(m.get("qty"));
        return x;
    }
}
