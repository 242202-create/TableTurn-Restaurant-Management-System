package tableturn;

import java.util.*;

/** One food item on the menu (Feature 1 + Feature 5). */
public class MenuItem {
    public int id;
    public String name = "", category = "General", description = "", icon = "🍽️";
    public String image = "";   // optional food photo as a data: URL (served separately by /api/img/menu/<id>)
    public double price;
    public boolean available = true;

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
        m.put("imgVer", image.isEmpty() ? 0 : Math.abs(image.hashCode()));
        return m;
    }

    /** Same as toMap() plus the photo itself (for the data file only). */
    public Map<String, Object> toStorage() {
        Map<String, Object> m = toMap();
        m.put("image", image);
        return m;
    }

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
