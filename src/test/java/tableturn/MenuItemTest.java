package tableturn;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class MenuItemTest {
    @Test
    public void fromMap_serverFields_preservesThem() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", 7.0);
        map.put("name", "Pizza");
        map.put("category", "Main");
        map.put("description", "Medium pizza");
        map.put("price", 999.0);
        map.put("available", true);

        MenuItem item = MenuItem.fromMap(map);
        assertEquals(7, item.id);
        assertEquals("Pizza", item.name);
        assertEquals(999.0, item.price, 0.001);
        assertTrue(item.available);
    }

    @Test
    public void fromMap_missingAvailable_defaultsToTrue() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", 1.0);
        map.put("name", "Tea");
        map.put("price", 100.0);
        assertTrue(MenuItem.fromMap(map).available);
    }

    @Test
    public void imageVersion_minimumIntegerHash_staysNonNegative() {
        MenuItem item = new MenuItem();
        item.image = "polygenelubricants";

        assertEquals(2_147_483_648L, item.toMap().get("imgVer"));
    }
}
