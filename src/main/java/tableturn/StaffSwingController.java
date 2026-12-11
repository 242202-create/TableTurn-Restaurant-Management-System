package tableturn;

import java.net.InetAddress;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Coordinates Swing staff actions with the application model. */
public final class StaffSwingController {
    private final Store store;

    /**
     * Creates a controller for a restaurant store.
     *
     * @param store model used by the staff screen
     */
    public StaffSwingController(Store store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    /**
     * Authenticates staff and returns the resulting session.
     *
     * @param username staff username
     * @param password staff password
     * @return active authenticated session
     */
    public Store.Session login(String username, String password) {
        Map<String, Object> result = store.login(username, password, InetAddress.getLoopbackAddress().getHostAddress());
        Store.Session session = store.session(String.valueOf(result.get("token")));
        if (session == null) throw new IllegalStateException("Login did not create an active staff session");
        return session;
    }

    /**
     * Returns the staff-visible orders for rendering.
     *
     * @return current order list
     */
    public List<Object> staffOrders() {
        return store.staffOrders();
    }

    /**
     * Applies a validated order status transition.
     *
     * @param orderId order identifier
     * @param nextStatus requested next status
     * @param role authenticated staff role
     * @return updated order representation
     */
    public Map<String, Object> setStatus(int orderId, String nextStatus, String role) {
        return store.setStatus(orderId, nextStatus, role);
    }

    /**
     * Registers an observer for model updates.
     *
     * @param observer listener to register
     */
    public void addChangeObserver(ChangeObserver observer) {
        store.addChangeObserver(observer);
    }

    /**
     * Removes an observer previously registered by this controller.
     *
     * @param observer listener to remove
     */
    public void removeChangeObserver(ChangeObserver observer) {
        store.removeChangeObserver(observer);
    }
}
