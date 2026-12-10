package tableturn;

import java.util.*;

/** A customer account. Password is never stored: only a random salt + PBKDF2 hash. */
public class Customer {
    public int id;
    public String name = "", phone = "", salt = "", hash = "";
    public long createdAt;

    /** Safe version that can be sent to the browser (no salt, no hash). */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("phone", phone);
        m.put("createdAt", createdAt);
        return m;
    }

    /** Full version for the data file only. */
    public Map<String, Object> toStorage() {
        Map<String, Object> m = toMap();
        m.put("salt", salt);
        m.put("hash", hash);
        return m;
    }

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
