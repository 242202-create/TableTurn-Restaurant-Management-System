package tableturn;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class StaffSwingControllerTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void controllerAuthenticatesAndReflectsObservedOrderChanges() {
        Path file = folder.getRoot().toPath().resolve("tableturn.json");
        Store store = new Store("swing-test", file, false);
        store.load();
        store.addStaff(Map.of("username", "manager", "role", "ADMIN", "password", "manager123"));
        StaffSwingController controller = new StaffSwingController(store);
        AtomicLong observedRevision = new AtomicLong();
        ChangeObserver observer = observedRevision::set;
        controller.addChangeObserver(observer);

        Store.Session session = controller.login("manager", "manager123");
        assertEquals("ADMIN", session.role());

        store.addMenu(Map.of("name", "Soup", "price", 250.0));
        Map<String, Object> created = store.createOrder(Map.of(
                "type", "PARCEL",
                "paymentMethod", "CASH",
                "items", List.of(Map.of("itemId", 1.0, "qty", 1.0))),
                session);
        Map<String, Object> accepted = controller.setStatus(
                ((Number) created.get("id")).intValue(), "ACCEPTED", session.role());

        assertEquals("ACCEPTED", accepted.get("status"));
        assertEquals(1, controller.staffOrders().size());
        assertTrue(observedRevision.get() > 0);
        controller.removeChangeObserver(observer);
    }
}
