package tableturn;

import java.util.*;

/** A customer account. Password is never stored: only a random salt + PBKDF2 hash. */
public class Customer {
    /** Stable customer identifier. */
    int id;
    /** Customer display name. */
    String name = "";
    /** Normalized contact phone number. */
    String phone = "";
    /** Random password salt, stored only in the data file. */
    String salt = "";
    /** PBKDF2 password hash, stored only in the data file. */
    String hash = "";
    /** Account creation time in epoch milliseconds. */
    long createdAt;

    /**
     * Returns customer information safe to expose to an authenticated client.
     *
     * @return customer details without password salt or hash
     */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("phone", phone);
        m.put("createdAt", createdAt);
        return m;
    }

    /**
     * Returns the complete representation used only for persistence.
     *
     * @return customer data including credential hash fields
     */
    public Map<String, Object> toStorage() {
        Map<String, Object> m = toMap();
        m.put("salt", salt);
        m.put("hash", hash);
        return m;
    }

    /**
     * Restores a customer from persisted data.
     *
     * @param m customer fields
     * @return restored customer
     */
    public static Customer fromMap(Map<String, Object> m) {
        Customer c = new Customer();
        c.id = (int) Json.n0(m.get("id"));
        c.name = Json.s(m.get("name"));
        c.phone = Json.s(m.get("phone"));
        c.salt = Json.s(m.get("salt"));
        c.hash = Json.s(m.get("hash"));
        c.createdAt = (long) Json.n0(m.get("createdAt"));
        return c;
    }
}
