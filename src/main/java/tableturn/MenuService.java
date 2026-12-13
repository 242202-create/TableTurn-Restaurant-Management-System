package tableturn;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Coordinates menu and image operations.
 */
final class MenuService {
    private final Store store;

    MenuService(Store store) {
        this.store = store;
    }

    List<Object> menuList() {
        List<Object> result = new ArrayList<>();
        for (MenuItem item : store.menuRecords()) {
            result.add(item.toMap());
        }
        return result;
    }

    Map<String, Object> addMenu(Map<String, Object> input) {
        MenuItem item = new MenuItem();
        fillMenu(item, input);
        item.id = store.nextMenuIdForService();
        store.menuRecords().add(item);
        store.persistForService();
        return item.toMap();
    }

    Map<String, Object> updateMenu(int id, Map<String, Object> input) {
        MenuItem item = store.findMenuForService(id);
        if (item == null) {
            throw new ApiException(404, "Menu item not found");
        }
        fillMenu(item, input);
        store.persistForService();
        return item.toMap();
    }

    Map<String, Object> setAvailability(int id, boolean available) {
        MenuItem item = store.findMenuForService(id);
        if (item == null) {
            throw new ApiException(404, "Menu item not found");
        }
        item.available = available;
        store.persistForService();
        return item.toMap();
    }

    void deleteMenu(int id) {
        MenuItem item = store.findMenuForService(id);
        if (item == null) {
            throw new ApiException(404, "Menu item not found");
        }
        store.menuRecords().remove(item);
        store.persistForService();
    }

    Object[] menuImage(int id) {
        MenuItem item = store.findMenuForService(id);
        if (item == null) {
            throw new ApiException(404, "No image");
        }
        return decodeImage(item.image);
    }

    Object[] logoImage() {
        return decodeImage(store.logoForService());
    }

    Object[] pamphletImage() {
        return decodeImage(store.pamphletForService());
    }

    private void fillMenu(MenuItem item, Map<String, Object> input) {
        String name = store.cleanForService(input.get("name"), 60);
        String category = store.cleanForService(input.get("category"), 30);
        double price = Json.n(input.get("price"));
        if (name.isEmpty()) {
            throw new ApiException(400, "Item name is required");
        }
        if (!(price >= 0 && price <= 1_000_000)) {
            throw new ApiException(400, "Enter a valid price");
        }
        item.name = name;
        item.category = category.isEmpty() ? "General" : category;
        item.price = Math.round(price * 100.0) / 100.0;
        item.description = store.cleanForService(input.get("description"), 200);
        String icon = store.cleanForService(input.get("icon"), 8);
        item.icon = icon.isEmpty() ? "🍽️" : icon;
        item.available = !input.containsKey("available")
                || Json.b(input.get("available"));
        if (input.containsKey("image")) {
            item.image = checkImage(Json.s(input.get("image")), 700_000);
        }
    }

    static String checkImage(String value, int maxLength) {
        String image = value.trim();
        if (image.isEmpty()) {
            return "";
        }
        if (!image.matches(
                "(?s)data:image/(png|jpeg|jpg|webp|gif);base64,[A-Za-z0-9+/=]+")
                || image.length() > maxLength) {
            throw new ApiException(400,
                    "Image must be a small PNG, JPG or WEBP picture");
        }
        return image;
    }

    private static Object[] decodeImage(String image) {
        if (image.isEmpty()) {
            throw new ApiException(404, "No image");
        }
        int comma = image.indexOf(',');
        int semicolon = image.indexOf(';');
        return new Object[]{
            image.substring(5, semicolon),
            Base64.getDecoder().decode(image.substring(comma + 1))
        };
    }
}
