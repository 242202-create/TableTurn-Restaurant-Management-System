package tableturn;

import java.util.*;

/** One food item on the menu (Feature 1 + Feature 5). */
public class MenuItem {
    /** Stable menu item identifier. */
    int id;
    /** Customer-facing item name. */
    String name = "";
    /** Menu category. */
    String category = "General";
    /** Optional item description. */
    String description = "";
    /** Optional visual icon used by the customer menu. */
    String icon = "🍽️";
    /** Optional food photo as a data URL, served separately by the image API. */
    String image = "";
    /** Unit price in the restaurant's configured currency. */
    double price;
    /** Whether customers may order this item. */
    boolean available = true;

    /**
     * Returns the public menu representation without the stored image data.
     *
     * @return public menu fields
     */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("category", category);
        m.put("description", description);
        m.put("icon", icon);
        m.put("price", price);
        m.put("available", available);
        m.put("hasImage", !image.isEmpty());
        m.put("imgVer", image.isEmpty() ? 0 : Integer.toUnsignedLong(image.hashCode()));
        return m;
    }

    /**
     * Returns the persistence representation including the photo.
     *
     * @return menu fields for the data file
     */
    public Map<String, Object> toStorage() {
        Map<String, Object> m = toMap();
        m.put("image", image);
        return m;
    }

    /**
     * Restores a menu item from its stored or public representation.
     *
     * @param m menu item data
     * @return restored menu item
     */
    public static MenuItem fromMap(Map<String, Object> m) {
        MenuItem x = new MenuItem();
        x.id = (int) Json.n0(m.get("id"));
        x.name = Json.s(m.get("name"));
        x.category = Json.s(m.get("category"));
        x.description = Json.s(m.get("description"));
        x.icon = Json.s(m.get("icon"));
        x.price = Json.n0(m.get("price"));
        x.available = !m.containsKey("available") || Json.b(m.get("available"));
        x.image = Json.s(m.get("image"));
        return x;
    }
}
