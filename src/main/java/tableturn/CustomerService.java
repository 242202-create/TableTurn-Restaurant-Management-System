package tableturn;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Coordinates customer accounts, sessions and customer-visible records.
 */
final class CustomerService {
    private static final long CUSTOMER_SESSION_MS = 30L * 24 * 3600_000;

    private final Store store;

    CustomerService(Store store) {
        this.store = store;
    }

    Map<String, Object> signup(Map<String, Object> input, String ip) {
        String name = store.cleanForService(input.get("name"), 40);
        String password = Json.s(input.get("password"));
        if (name.length() < 2) {
            throw new ApiException(400, "Please enter your name");
        }
        String phone = AccountSecurity.normalizePhone(Json.s(input.get("phone")));
        AccountSecurity.validatePassword(password);
        synchronized (store) {
            store.guardForService("signup-ip:" + ip);
            if (findByPhone(phone) != null) {
                throw new ApiException(409,
                        "This mobile number already has an account. Please login.");
            }
            store.failForService("signup-ip:" + ip,
                    10, 3600_000L, 3600_000L);
        }
        byte[] salt = store.randomBytesForService(16);
        String hash = AccountSecurity.hashPassword(password, salt);
        synchronized (store) {
            if (findByPhone(phone) != null) {
                throw new ApiException(409,
                        "This mobile number already has an account. Please login.");
            }
            Customer customer = new Customer();
            customer.id = store.nextCustomerIdForService();
            customer.name = name;
            customer.phone = phone;
            customer.salt = store.hexForService(salt);
            customer.hash = hash;
            customer.createdAt = System.currentTimeMillis();
            store.customerRecords().add(customer);
            store.persistForService();
            return customerSession(customer);
        }
    }

    Map<String, Object> login(String phoneRaw, String password, String ip) {
        String phone;
        try {
            phone = AccountSecurity.normalizePhone(phoneRaw);
        } catch (ApiException exception) {
            throw new ApiException(401, "Wrong mobile number or password");
        }
        String ipKey = "cust-ip:" + ip + ":" + phone;
        String phoneKey = "cust-phone:" + phone;
        Customer customer;
        synchronized (store) {
            store.guardForService(ipKey);
            store.guardForService(phoneKey);
            customer = findByPhone(phone);
        }
        byte[] salt = customer != null
                ? AccountSecurity.decodeHex(customer.salt)
                : new byte[16];
        String hash = AccountSecurity.hashPassword(password, salt);
        synchronized (store) {
            boolean valid = customer != null
                    && AccountSecurity.hashesMatch(customer.hash, hash);
            if (!valid) {
                store.failForService(ipKey, 5, 15 * 60_000L, 5 * 60_000L);
                store.failForService(phoneKey, 25, 15 * 60_000L, 5 * 60_000L);
                throw new ApiException(401, "Wrong mobile number or password");
            }
            store.clearFailsForService(ipKey);
            return customerSession(customer);
        }
    }

    Map<String, Object> customerMe(Store.Session session) {
        Customer customer = store.customerForService(
                Integer.parseInt(session.user()));
        if (customer == null) {
            throw new ApiException(401,
                    "Account not found, please login again");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("customer", customer.toMap());
        return result;
    }

    Map<String, Object> changePassword(
            Store.Session session, String oldPassword, String newPassword) {
        AccountSecurity.validatePassword(newPassword);
        Customer customer;
        synchronized (store) {
            customer = store.customerForService(Integer.parseInt(session.user()));
            if (customer == null) {
                throw new ApiException(401,
                        "Account not found, please login again");
            }
            store.guardForService("chg:" + customer.id);
        }
        String oldHash = AccountSecurity.hashPassword(
                oldPassword, AccountSecurity.decodeHex(customer.salt));
        byte[] salt = store.randomBytesForService(16);
        String newHash = AccountSecurity.hashPassword(newPassword, salt);
        synchronized (store) {
            if (!AccountSecurity.hashesMatch(customer.hash, oldHash)) {
                store.failForService("chg:" + customer.id,
                        5, 15 * 60_000L, 5 * 60_000L);
                throw new ApiException(400, "Old password is wrong");
            }
            store.clearFailsForService("chg:" + customer.id);
            customer.salt = store.hexForService(salt);
            customer.hash = newHash;
            store.persistForService();
            return Map.of("ok", true);
        }
    }

    List<Object> customerOrders(Store.Session session) {
        int customerId = Integer.parseInt(session.user());
        List<Object> result = new ArrayList<>();
        for (int index = store.orderRecords().size() - 1;
                index >= 0 && result.size() < Store.MAX_CUSTOMER_ORDERS;
                index--) {
            if (store.orderRecords().get(index).customerId == customerId) {
                result.add(store.orderRecords().get(index).toMap());
            }
        }
        return result;
    }

    Map<String, Object> customerRefundRequest(
            Map<String, Object> input, Store.Session session) {
        int orderId = (int) Json.n0(input.get("orderId"));
        Order order = store.findOrderForService(orderId);
        if (order == null || order.customerId != Integer.parseInt(session.user())) {
            throw new ApiException(404, "Order not found");
        }
        return store.requestRefundForService(orderId,
                Json.n0(input.get("amount")), Json.s(input.get("reason")),
                session.user());
    }

    List<Object> customerRefunds(Store.Session session) {
        int customerId = Integer.parseInt(session.user());
        List<Object> result = new ArrayList<>();
        for (Map<String, Object> refund : store.refundRecords()) {
            Order order = store.findOrderForService(
                    (int) Json.n0(refund.get("orderId")));
            if (order != null && order.customerId == customerId) {
                Map<String, Object> row = new LinkedHashMap<>(refund);
                String status = Json.s(row.get("status"));
                if ("REQUESTED".equals(status)) {
                    row.put("status", "PENDING");
                }
                if ("COMPLETED".equals(status)) {
                    row.put("status", "REFUNDED");
                }
                if ("PROCESSING".equals(status) || "FAILED".equals(status)) {
                    row.put("processStatus", status);
                    row.put("status", "APPROVED");
                }
                result.add(row);
            }
        }
        return result;
    }

    List<Object> adminCustomers() {
        List<Object> result = new ArrayList<>();
        for (int index = store.customerRecords().size() - 1;
                index >= 0; index--) {
            Customer customer = store.customerRecords().get(index);
            Map<String, Object> row = customer.toMap();
            int orderCount = 0;
            for (Order order : store.orderRecords()) {
                if (order.customerId == customer.id) {
                    orderCount++;
                }
            }
            row.put("orders", orderCount);
            result.add(row);
        }
        return result;
    }

    Map<String, Object> resetCustomerPassword(int id) {
        String temporary = store.randomTextForService(8);
        byte[] salt = store.randomBytesForService(16);
        String hash = AccountSecurity.hashPassword(temporary, salt);
        synchronized (store) {
            Customer customer = store.customerForService(id);
            if (customer == null) {
                throw new ApiException(404, "Customer not found");
            }
            customer.salt = store.hexForService(salt);
            customer.hash = hash;
            store.invalidateCustomerSessionsForService(id);
            store.persistForService();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("name", customer.name);
            result.put("phone", customer.phone);
            result.put("password", temporary);
            return result;
        }
    }

    private Customer findByPhone(String phone) {
        for (Customer customer : store.customerRecords()) {
            if (customer.phone.equals(phone)) {
                return customer;
            }
        }
        return null;
    }

    private Map<String, Object> customerSession(Customer customer) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", store.newSessionForService(
                String.valueOf(customer.id), "CUSTOMER", CUSTOMER_SESSION_MS));
        result.put("customer", customer.toMap());
        return result;
    }
}
