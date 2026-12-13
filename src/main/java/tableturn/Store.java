package tableturn;

import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * All business logic + data storage.
 * Data is kept in memory and saved to data/tableturn.json after every change.
 */
public final class Store {
    private static final int MAX_SESSIONS = 2_000;
    private static final int MAX_AUDIT_LOGS = 5_000;
    private static final int MAX_STAFF_ORDERS = 300;
    static final int MAX_CUSTOMER_ORDERS = 50;
    private static final int MAX_TABLES = 100;
    private static final int MAX_PREPARATION_MINUTES = 180;
    private static final int MAX_ETA_MINUTES = 240;
    static final long ONE_DAY_MILLIS = 86_400_000L;

    private static final Logger LOGGER = Logger.getLogger(Store.class.getName());
    /** true when running on a hosting service (hosting services always set PORT). */
    public static final boolean HOSTED = System.getenv("PORT") != null;
    // HOSTED must be declared before I, because the constructor below reads it.
    private static final Map<String, Store> REG = new LinkedHashMap<>();   // extra restaurants (slug -> store)
    public static final Store I = new Store("default", Paths.get(env("TT_DATA_DIR", "data"), "tableturn.json"), true);

    /** Authenticated actor and session expiration data. */
    public record Session(String user, String role, long exp) {}

    /** Restaurant URL slug. */
    public final String slug;
    private final Path file;
    private final boolean isDefault;
    private final List<MenuItem> menu = new ArrayList<>();
    private final List<Order> orders = new ArrayList<>();
    private final List<Customer> customers = new ArrayList<>();
    private final List<Map<String, Object>> staffAcc = new ArrayList<>(); // extra staff accounts made by admin: username, role, salt, hash
    private int nextMenuId = 1, nextOrderId = 1001, nextCustomerId = 1;
    private String restaurantName = "Chaudhary Sweets & Bakers";
    private int tables = 10;
    private double taxPercent = 5;
    private String tagline = "", phone = "", address = "", website = "", currency = "Rs", logo = "";
    private String pamphlet = "";   // picture of the printed menu / pamphlet, shown on top of the digital menu
    private int prepMinutes = 15;  // normal preparation time of one order (minutes)
    private String openingHours = "";
    private boolean restaurantOpen = true;
    private String ownerPhone = "", supportPhone = "", kitchenPhone = "", servicePhone = "";
    private String tableSecret = "";   // secret that makes every table's QR code unguessable
    private final Map<String, Boolean> paymentMethods = new LinkedHashMap<>();
    private final List<Map<String, Object>> refunds = new ArrayList<>();
    private final List<Map<String, Object>> feedback = new ArrayList<>();
    private final List<Map<String, Object>> conversations = new ArrayList<>();
    private final List<Map<String, Object>> auditLogs = new ArrayList<>();
    private final Map<String, String> merchantSettings = new LinkedHashMap<>();
    private final Map<String, String> environmentMerchantSettings = new LinkedHashMap<>();
    private final Map<String, Object> externalPaymentLocks = new HashMap<>();
    private final AutoSaveService autoSaveService = new AutoSaveService(this::save);
    private final FeedbackChatService feedbackChatService = new FeedbackChatService(this);
    private final ReportingService reportingService = new ReportingService(this);
    private final MenuService menuService = new MenuService(this);
    private final PaymentConfigurationService paymentConfigurationService =
            new PaymentConfigurationService(this);
    private final CustomerService customerService = new CustomerService(this);
    private final GroqAiService groqAiService = new GroqAiService();
    private long changeRevision;
    private final Set<ChangeObserver> changeObservers = Collections.newSetFromMap(new IdentityHashMap<>());

    // Staff accounts (admin + kitchen). Passwords come from environment variables.
    private final Map<String, String[]> users = new HashMap<>();
    private final Map<String, Session> sessions = new HashMap<>();
    private final SecureRandom rnd = new SecureRandom();
    /** Lines printed once at startup (passwords are never shown on the website). */
    public final List<String> startupNotes = new ArrayList<>();

    /**
     * Creates a restaurant store for production or test use.
     *
     * @param slug restaurant slug
     * @param file JSON persistence file
     * @param isDefault true for the default platform restaurant
     */
    Store(String slug, Path file, boolean isDefault) {
        this.slug = slug; this.file = file; this.isDefault = isDefault;
        applyMerchantEnvironment();
        paymentMethods.put("CASH", true);
        paymentMethods.put("DEBIT_CARD", true);
        paymentMethods.put("CREDIT_CARD", true);
        paymentMethods.put("JAZZCASH", false);
        paymentMethods.put("EASYPAISA", false);
        paymentMethods.put("ONLINE", true);
        if (!isDefault) return;   // extra restaurants have no built-in accounts: their admin is created by the platform owner
        String admin = System.getenv("TT_ADMIN_PASS"), kitchen = System.getenv("TT_KITCHEN_PASS");
        boolean haveAdmin = admin != null && !admin.isBlank(), haveKitchen = kitchen != null && !kitchen.isBlank();
        if (!haveAdmin) admin = HOSTED ? randomText(12) : "admin123";
        if (!haveKitchen) kitchen = HOSTED ? randomText(12) : "kitchen123";
        users.put("admin", new String[]{admin, "ADMIN"});
        users.put("kitchen", new String[]{kitchen, "KITCHEN"});
        if (!HOSTED) {
            startupNotes.add("Staff logins (local only): admin / " + admin + "   kitchen / " + kitchen);
        } else {
            if (haveAdmin && haveKitchen) startupNotes.add("Staff passwords loaded from TT_ADMIN_PASS and TT_KITCHEN_PASS.");
            else {
                startupNotes.add("WARNING: TT_ADMIN_PASS / TT_KITCHEN_PASS not set. Temporary passwords for THIS run only:");
                startupNotes.add("   admin / " + admin + "     kitchen / " + kitchen);
                startupNotes.add("Set both environment variables on your host to keep passwords fixed.");
            }
            if (haveAdmin && admin.length() < 8) startupNotes.add("WARNING: admin password is shorter than 8 characters.");
        }
    }

    private static String env(String k, String def) {
        String v = System.getenv(k);
        return v == null || v.isBlank() ? def : v;
    }

    List<Map<String, Object>> feedbackRecords() {
        return feedback;
    }

    synchronized List<Map<String, Object>> feedbackSnapshotForInsights() {
        List<Map<String, Object>> snapshot = new ArrayList<>();
        for (Map<String, Object> row : feedback) {
            Map<String, Object> safe = new LinkedHashMap<>();
            safe.put("type", row.get("type"));
            safe.put("rating", row.get("rating"));
            safe.put("review", row.get("review"));
            snapshot.add(safe);
        }
        return snapshot;
    }

    /**
     * Summarizes the restaurant's feedback on demand using the configured Groq API key.
     *
     * @return AI-generated themes, review count, and model name
     */
    public Map<String, Object> feedbackInsights() {
        return groqAiService.summarizeFeedback(feedbackSnapshotForInsights());
    }

    /**
     * Suggests a description without changing the saved menu item.
     *
     * @param name item name
     * @param category item category
     * @return suggested description and model
     */
    public Map<String, Object> suggestMenuDescription(String name, String category) {
        return groqAiService.suggestMenuDescription(
                cleanForService(name, 60), cleanForService(category, 30));
    }

    /**
     * Summarizes an aggregate report without sending customer records.
     *
     * @param filters report date filters
     * @return AI summary and model
     */
    public Map<String, Object> reportInsights(Map<String, String> filters) {
        return groqAiService.summarizeReport(reports(filters));
    }

    /**
     * Creates a staff-only chat reply draft without sending a message.
     *
     * @param conversationId conversation identifier
     * @param session authorized staff session
     * @return draft text and model
     */
    public Map<String, Object> chatReplyDraft(String conversationId, Session session) {
        List<Map<String, Object>> messages;
        synchronized (this) {
            messages = feedbackChatService.chatMessagesForDraft(conversationId, session);
        }
        return groqAiService.draftChatReply(messages);
    }

    List<Map<String, Object>> conversationRecords() {
        return conversations;
    }

    List<Map<String, Object>> refundRecords() {
        return refunds;
    }

    List<Order> orderRecords() {
        return orders;
    }

    Map<String, Boolean> paymentMethodRecords() {
        return paymentMethods;
    }

    List<MenuItem> menuRecords() {
        return menu;
    }

    List<Customer> customerRecords() {
        return customers;
    }

    synchronized int nextMenuIdForService() {
        return nextMenuId++;
    }

    synchronized int nextCustomerIdForService() {
        return nextCustomerId++;
    }

    String logoForService() {
        return logo;
    }

    String pamphletForService() {
        return pamphlet;
    }

    Map<String, String> merchantSettingsForService() {
        return merchantSettings;
    }

    String merchantValueForService(String key) {
        return merchantValue(key);
    }

    boolean isDefaultForService() {
        return isDefault;
    }

    void guardForService(String key) {
        guard(key);
    }

    void failForService(String key, int max, long windowMs, long lockMs) {
        fail(key, max, windowMs, lockMs);
    }

    void clearFailsForService(String key) {
        clearFails(key);
    }

    byte[] randomBytesForService(int length) {
        return randomBytes(length);
    }

    String randomTextForService(int length) {
        return randomText(length);
    }

    String hexForService(byte[] bytes) {
        return hex(bytes);
    }

    String newSessionForService(String user, String role, long lifetimeMs) {
        return newSession(user, role, lifetimeMs);
    }

    void invalidateCustomerSessionsForService(int id) {
        sessions.values().removeIf(session ->
                session.role().equals("CUSTOMER")
                        && session.user().equals(String.valueOf(id)));
    }

    Map<String, Object> requestRefundForService(
            int orderId, double amount, String reason, String actor) {
        return requestRefund(orderId, amount, reason, actor);
    }

    String restaurantNameForService() {
        return restaurantName;
    }

    Customer customerForService(int id) {
        return findCustomer(id);
    }

    Order findOrderForService(int id) {
        return findOrder(id);
    }

    MenuItem findMenuForService(int id) {
        return findMenu(id);
    }

    String cleanForService(Object value, int maxLength) {
        return clean(value, maxLength);
    }

    void auditForService(String actor, String action, String target,
            Map<String, Object> details) {
        audit(actor, action, target, details);
    }

    void persistForService() {
        save();
    }

    long parseDateForService(String value, boolean endOfDay) {
        return parseDate(value, endOfDay);
    }

    double roundForService(double value) {
        return r2(value);
    }

    private void applyMerchantEnvironment() {
        Map<String, String> envKeys = new LinkedHashMap<>();
        envKeys.put("TT_STRIPE_SECRET_KEY", "STRIPE_SECRET_KEY");
        envKeys.put("TT_STRIPE_WEBHOOK_SECRET", "STRIPE_WEBHOOK_SECRET");
        envKeys.put("TT_STRIPE_PUBLIC_BASE_URL", "STRIPE_PUBLIC_BASE_URL");
        envKeys.put("TT_STRIPE_CURRENCY", "STRIPE_CURRENCY");
        envKeys.put("TT_JAZZCASH_ACCOUNT_NAME", "JAZZCASH_ACCOUNT_NAME");
        envKeys.put("TT_JAZZCASH_ACCOUNT_NUMBER", "JAZZCASH_ACCOUNT_NUMBER");
        envKeys.put("TT_JAZZCASH_INSTRUCTIONS", "JAZZCASH_INSTRUCTIONS");
        envKeys.put("TT_EASYPAISA_ACCOUNT_NAME", "EASYPAISA_ACCOUNT_NAME");
        envKeys.put("TT_EASYPAISA_ACCOUNT_NUMBER", "EASYPAISA_ACCOUNT_NUMBER");
        envKeys.put("TT_EASYPAISA_INSTRUCTIONS", "EASYPAISA_INSTRUCTIONS");
        for (Map.Entry<String, String> e : envKeys.entrySet()) {
            String value = System.getenv(e.getKey());
            if (value != null && !value.isBlank()) environmentMerchantSettings.put(e.getValue(), value.trim());
        }
    }

    private String merchantValue(String key) {
        if (environmentMerchantSettings.containsKey(key)) return environmentMerchantSettings.get(key);
        return merchantSettings.getOrDefault(key, "");
    }

    private String randomText(int n) {
        String a = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(a.charAt(rnd.nextInt(a.length())));
        return b.toString();
    }

    private static String hex(byte[] raw) {
        StringBuilder t = new StringBuilder();
        for (byte b : raw) t.append(String.format("%02x", b));
        return t.toString();
    }

    // ===================== brute-force protection =====================
    private static final class Attempts { int count; long first, lockUntil; }
    private final Map<String, Attempts> attempts = new HashMap<>();

    /** Throws 429 if this key is currently locked. */
    private void guard(String key) {
        Attempts a = attempts.get(key);
        long now = System.currentTimeMillis();
        if (a != null && a.lockUntil > now) {
            long min = (a.lockUntil - now + 59_999) / 60_000;
            throw new ApiException(429, "Too many attempts. Please try again in " + min + " minute(s).");
        }
    }

    /** Record one failed attempt; lock the key for lockMs after max failures inside windowMs. */
    private void fail(String key, int max, long windowMs, long lockMs) {
        long now = System.currentTimeMillis();
        if (attempts.size() > 5000) attempts.values().removeIf(x -> x.lockUntil < now && now - x.first > windowMs);
        Attempts a = attempts.computeIfAbsent(key, k -> new Attempts());
        if (a.count == 0 || now - a.first > windowMs) { a.count = 0; a.first = now; }
        a.count++;
        if (a.count >= max) { a.lockUntil = now + lockMs; a.count = 0; }
    }

    private void clearFails(String key) { attempts.remove(key); }

    private synchronized Object externalPaymentLock(String key) {
        return externalPaymentLocks.computeIfAbsent(key, k -> new Object());
    }

    // ===================== sessions =====================
    private String newSession(String user, String role, long lifetimeMs) {
        pruneSessions();
        byte[] raw = new byte[24];
        rnd.nextBytes(raw);
        String t = hex(raw);
        sessions.put(t, new Session(user, role, System.currentTimeMillis() + lifetimeMs));
        return t;
    }

    private void pruneSessions() {
        if (sessions.size() < MAX_SESSIONS) return;
        long now = System.currentTimeMillis();
        sessions.values().removeIf(x -> x.exp() < now);
    }

    /**
     * Returns the active session for a token.
     *
     * @param token session token
     * @return session or null when expired/unknown
     */
    public synchronized Session session(String token) {
        Session s = sessions.get(token);
        if (s == null) return null;
        if (s.exp() < System.currentTimeMillis()) { sessions.remove(token); return null; }
        return s;
    }

    /** Invalidates a session token.
     *
     * @param token session token
     */
    public synchronized void logout(String token) { sessions.remove(token); }

    /**
     * Starts background persistence flushes for the application lifecycle.
     */
    public void startAutoSave() {
        autoSaveService.start();
    }

    /**
     * Stops background persistence flushes.
     */
    public void stopAutoSave() {
        autoSaveService.close();
    }

    public synchronized long awaitChange(long since, long waitMillis) throws InterruptedException {
        long deadline = System.currentTimeMillis() + waitMillis;
        while (changeRevision <= since && waitMillis > 0) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) break;
            wait(remaining);
        }
        return changeRevision;
    }

    /**
     * Registers an observer for committed Store state revisions.
     *
     * @param observer observer to register
     */
    public synchronized void addChangeObserver(ChangeObserver observer) {
        if (observer != null) changeObservers.add(observer);
    }

    /**
     * Removes a previously registered change observer.
     *
     * @param observer observer to remove
     */
    public synchronized void removeChangeObserver(ChangeObserver observer) {
        changeObservers.remove(observer);
    }

    private void notifyObservers() {
        long revision = changeRevision;
        for (ChangeObserver observer : changeObservers) observer.onChange(revision);
    }

    /**
     * Returns unpaid orders using a Java stream pipeline.
     *
     * @return unpaid orders newest first
     */
    public synchronized List<Order> unpaidOrdersNewestFirst() {
        return orders.stream()
                .filter(order -> !"PAID".equals(order.paymentStatus))
                .sorted(Comparator.comparingLong((Order order) -> order.createdAt).reversed())
                .toList();
    }

    // ===================== staff login =====================
    /**
     * Authenticates a staff account.
     *
     * @param user username
     * @param pass password
     * @param ip client address
     * @return login token and role
     */
    public synchronized Map<String, Object> login(String user, String pass, String ip) {
        String u = user.toLowerCase();
        String k1 = "staff-ip:" + ip + ":" + u, k2 = "staff-user:" + u;
        guard(k1); guard(k2);
        String[] c = users.get(u);
        String role = c != null ? c[1] : null;
        boolean ok;
        if (c != null) {
            ok = MessageDigest.isEqual(c[0].getBytes(StandardCharsets.UTF_8), pass.getBytes(StandardCharsets.UTF_8));
        } else {
            Map<String, Object> a = findStaff(u);
            ok = false;
            if (a != null) {
                String h = AccountSecurity.hashPassword(pass,
                        AccountSecurity.decodeHex(Json.s(a.get("salt"))));
                ok = MessageDigest.isEqual(h.getBytes(StandardCharsets.UTF_8), Json.s(a.get("hash")).getBytes(StandardCharsets.UTF_8));
                role = Json.s(a.get("role"));
            }
        }
        if (!ok) {
            fail(k1, 5, 15 * 60_000L, 5 * 60_000L);
            fail(k2, 25, 15 * 60_000L, 5 * 60_000L);
            throw new ApiException(401, "Wrong username or password");
        }
        clearFails(k1);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("token", newSession(u, role, 12L * 3600_000));
        m.put("user", u);
        m.put("role", role);
        return m;
    }

    // ===================== staff accounts (made by admin) =====================
    private Map<String, Object> findStaff(String u) {
        for (Map<String, Object> a : staffAcc) if (Json.s(a.get("username")).equals(u)) return a;
        return null;
    }

    /** Returns staff accounts for the administrator screen without credentials. */
    /** Returns staff accounts without credential hashes.
     *
     * @return staff account summaries
     */
    public synchronized List<Object> adminStaff() {
        List<Object> l = new ArrayList<>();
        for (Map.Entry<String, String[]> e : users.entrySet())
            l.add(new LinkedHashMap<>(Map.of("username", e.getKey(), "role", e.getValue()[1], "builtIn", true)));
        for (Map<String, Object> a : staffAcc)
            l.add(new LinkedHashMap<>(Map.of("username", a.get("username"), "role", a.get("role"), "builtIn", false)));
        return l;
    }

    /**
     * Creates a staff account.
     *
     * @param in staff fields
     * @return created account summary
     */
    public Map<String, Object> addStaff(Map<String, Object> in) {
        String u = Json.s(in.get("username")).trim().toLowerCase();
        String role = Json.s(in.get("role")).toUpperCase();
        String pass = Json.s(in.get("password"));
        if (!u.matches("[a-z0-9_.]{3,20}")) throw new ApiException(400, "Username: 3-20 letters, numbers, dot or underscore");
        if (!List.of("OWNER", "ADMIN", "KITCHEN", "MANAGER", "CASHIER", "SUPPORT", "STAFF", "WAITER", "DELIVERY").contains(role))
            throw new ApiException(400, "Select OWNER, ADMIN, KITCHEN, MANAGER, CASHIER, SUPPORT, STAFF, WAITER or DELIVERY");
        AccountSecurity.validatePassword(pass);
        byte[] salt = randomBytes(16);
        String h = AccountSecurity.hashPassword(pass, salt);
        synchronized (this) {
            if (users.containsKey(u) || findStaff(u) != null) throw new ApiException(409, "This username already exists");
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("username", u); a.put("role", role); a.put("salt", hex(salt)); a.put("hash", h);
            staffAcc.add(a);
            save();
            return Map.of("username", u, "role", role);
        }
    }

    /**
     * Replaces a staff account password.
     *
     * @param u username
     * @param pass new password
     * @return operation result
     */
    public Map<String, Object> setStaffPassword(String u, String pass) {
        AccountSecurity.validatePassword(pass);
        byte[] salt = randomBytes(16);
        String h = AccountSecurity.hashPassword(pass, salt);
        synchronized (this) {
            Map<String, Object> a = findStaff(u);
            if (a == null) throw new ApiException(404, "Staff account not found (built-in accounts use the server password settings)");
            a.put("salt", hex(salt)); a.put("hash", h);
            sessions.values().removeIf(x -> x.user().equals(u) && !x.role().equals("CUSTOMER"));
            save();
            return Map.of("ok", true);
        }
    }

    /**
     * Deletes a staff account.
     *
     * @param u username
     * @return operation result
     */
    public synchronized Map<String, Object> deleteStaff(String u) {
        Map<String, Object> a = findStaff(u);
        if (a == null) throw new ApiException(404, "Staff account not found (built-in accounts cannot be deleted)");
        staffAcc.remove(a);
        sessions.values().removeIf(x -> x.user().equals(u) && !x.role().equals("CUSTOMER"));
        save();
        return Map.of("ok", true);
    }

    // ===================== customer accounts =====================
    /** 03001234567, +92 300 1234567, 923001234567 all become 03001234567. */
    /**
     * Normalizes a phone number into the account lookup format.
     *
     * @param raw supplied phone number
     * @return normalized digits
     */
    public static String normPhone(String raw) {
        return AccountSecurity.normalizePhone(raw);
    }

    private Customer findCustomer(int id) {
        for (Customer c : customers) if (c.id == id) return c;
        return null;
    }

    /** New user: create an account and log in immediately. */
    /**
     * Creates a customer account and starts an authenticated session.
     *
     * @param in validated signup fields
     * @param ip client address for rate limiting
     * @return customer session token and safe customer details
     */
    public Map<String, Object> signup(Map<String, Object> in, String ip) {
        return customerService.signup(in, ip);
    }

    /** Existing user: login directly with mobile number + password. */
    /**
     * Authenticates a customer using a phone number and password.
     *
     * @param phoneRaw supplied phone number
     * @param pass account password
     * @param ip client address for rate limiting
     * @return customer session token and safe customer details
     */
    public Map<String, Object> customerLogin(String phoneRaw, String pass, String ip) {
        return customerService.login(phoneRaw, pass, ip);
    }

    /**
     * Returns the authenticated customer's safe profile.
     *
     * @param se customer session
     * @return customer profile
     */
    public synchronized Map<String, Object> customerMe(Session se) {
        return customerService.customerMe(se);
    }

    /**
     * Changes an authenticated customer's password.
     *
     * @param se customer session
     * @param oldPass current password
     * @param newPass replacement password
     * @return operation result
     */
    public Map<String, Object> changePassword(Session se, String oldPass, String newPass) {
        return customerService.changePassword(se, oldPass, newPass);
    }

    /**
     * Lists a customer's orders.
     *
     * @param se customer session
     * @return newest customer orders
     */
    public synchronized List<Object> customerOrders(Session se) {
        return customerService.customerOrders(se);
    }

    /**
     * Creates a customer refund request.
     *
     * @param in refund fields
     * @param se customer session
     * @return refund request
     */
    public synchronized Map<String, Object> customerRefundRequest(Map<String, Object> in, Session se) {
        return customerService.customerRefundRequest(in, se);
    }

    /**
     * Lists customer-visible refund requests.
     *
     * @param se customer session
     * @return refund records
     */
    public synchronized List<Object> customerRefunds(Session se) {
        return customerService.customerRefunds(se);
    }

    /**
     * Lists customer refund, feedback and chat notifications.
     *
     * @param se customer session
     * @return notifications
     */
    public synchronized List<Object> customerNotifications(Session se) {
        return feedbackChatService.customerNotifications(se);
    }

    /**
     * Submits verified customer feedback.
     *
     * @param in feedback fields
     * @param se customer session
     * @return saved feedback
     */
    public synchronized Map<String, Object> submitFeedback(Map<String, Object> in, Session se) {
        return feedbackChatService.submitFeedback(in, se);
    }

    /**
     * Lists feedback visible to the staff role.
     *
     * @param se staff session
     * @return feedback records
     */
    public synchronized List<Object> feedbackList(Session se) {
        return feedbackChatService.feedbackList(se);
    }

    /**
     * Lists feedback submitted by a customer.
     *
     * @param se customer session
     * @return feedback records
     */
    public synchronized List<Object> customerFeedback(Session se) {
        return feedbackChatService.customerFeedback(se);
    }

    /**
     * Replies to visible feedback.
     *
     * @param id feedback identifier
     * @param reply staff response
     * @param se staff session
     * @return updated feedback
     */
    public synchronized Map<String, Object> replyFeedback(String id, String reply, Session se) {
        return feedbackChatService.replyFeedback(id, reply, se);
    }

    /**
     * Updates a visible feedback status.
     *
     * @param id feedback identifier
     * @param status new status
     * @param se staff session
     * @return updated feedback
     */
    public synchronized Map<String, Object> updateFeedbackStatus(String id, String status, Session se) {
        return feedbackChatService.updateFeedbackStatus(id, status, se);
    }

    /**
     * Lists conversations accessible to the session.
     *
     * @param se authenticated session
     * @return conversations
     */
    public synchronized List<Object> listChats(Session se) {
        return feedbackChatService.listChats(se);
    }

    /**
     * Adds a message to an accessible conversation.
     *
     * @param conversationId conversation identifier, or empty to create one
     * @param message message text
     * @param department customer-selected department
     * @param orderId optional related order
     * @param se authenticated session
     * @return updated conversation
     */
    public synchronized Map<String, Object> postChatMessage(String conversationId, String message,
            String department, int orderId, Session se) {
        return feedbackChatService.postChatMessage(conversationId, message,
                department, orderId, se);
    }

    // ----- admin: see customers and give a temporary password to someone who forgot theirs -----
    /** Returns customer account summaries without password credentials. */
    public synchronized List<Object> adminCustomers() {
        return customerService.adminCustomers();
    }

    /**
     * Generates a temporary password for a customer.
     *
     * @param id customer identifier
     * @return customer details and temporary password
     */
    public Map<String, Object> resetCustomerPassword(int id) {
        return customerService.resetCustomerPassword(id);
    }

    // ===================== table QR keys (dine-in only from the table QR) =====================
    private String tableToken(int n) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(tableSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return hex(mac.doFinal(("table:" + n).getBytes(StandardCharsets.UTF_8))).substring(0, 16);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean tableKeyOk(double t, String key) {
        if (!(t >= 1 && t <= tables) || t != Math.floor(t)) return false;
        return MessageDigest.isEqual(tableToken((int) t).getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8));
    }

    /** Customer page asks this when opened from a table QR. */
    /**
     * Checks that a dine-in table key matches the configured table.
     *
     * @param no table number
     * @param key secret key from the table QR code
     * @return validation result and safe restaurant details
     */
    public synchronized Map<String, Object> checkTable(String no, String key) {
        if (!tableKeyOk(Json.n(no), key))
            throw new ApiException(400, "This table QR code is not valid. Please scan the QR code on your table.");
        return Map.of("ok", true, "table", (int) Json.n(no));
    }

    /** Admin: one key per table, used to print the table QR codes. */
    /** Returns staff-only table QR tokens for printing. */
    public synchronized Map<String, Object> qrTokens() {
        List<Object> l = new ArrayList<>();
        for (int i = 1; i <= tables; i++) l.add(Map.of("table", i, "key", tableToken(i)));
        return Map.of("tables", l);
    }

    /** Admin: new secret. All printed table QR codes stop working (use if a QR leaked). */
    /** Replaces all table QR keys and persists the new secrets. */
    public synchronized Map<String, Object> rotateQrKeys() {
        tableSecret = hex(randomBytes(24));
        save();
        return qrTokens();
    }

    private byte[] randomBytes(int n) { byte[] b = new byte[n]; rnd.nextBytes(b); return b; }

    // ===================== many restaurants (each has its own menu, QR codes, staff and orders) =====================
    /**
     * Returns a registered restaurant store.
     *
     * @param slug restaurant slug
     * @return restaurant store
     */
    public static Store of(String slug) {
        if (slug == null || slug.isBlank() || slug.equals("default")) return I;
        synchronized (REG) {
            Store st = REG.get(slug.toLowerCase());
            if (st == null) throw new ApiException(404, "Restaurant not found");
            return st;
        }
    }

    /** Loads all restaurant stores from the configured data directory. */
    public static void loadAll() {
        Path dir = Paths.get(env("TT_DATA_DIR", "data"), "restaurants");
        if (!Files.isDirectory(dir)) return;
        try (var ds = Files.newDirectoryStream(dir)) {
            for (Path d : ds) {
                Path directoryName = d.getFileName();
                if (directoryName == null) continue;
                String sl = directoryName.toString();
                if (!sl.matches("[a-z0-9-]{3,30}") || !Files.exists(d.resolve("tableturn.json"))) continue;
                Store st = new Store(sl, d.resolve("tableturn.json"), false);
                st.load();
                synchronized (REG) { REG.put(sl, st); }
            }
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Could not read restaurants folder " + dir, e);
        }
    }

    /**
     * Creates a restaurant and owner account.
     *
     * @param name restaurant name
     * @param slug unique link name
     * @param adminUser owner username
     * @param adminPass owner password
     * @return restaurant summary
     */
    public static Map<String, Object> createRestaurant(String name, String slug, String adminUser, String adminPass) {
        name = clean(name, 50); slug = Json.s(slug).trim().toLowerCase();
        if (name.isEmpty()) throw new ApiException(400, "Restaurant name is required");
        if (!slug.matches("[a-z0-9-]{3,30}") || slug.equals("default")) throw new ApiException(400, "Link name: 3-30 small letters, numbers or - (example: lahori-dera)");
        Store st;
        synchronized (REG) {
            if (REG.containsKey(slug)) throw new ApiException(409, "This link name is already used");
            st = new Store(slug, Paths.get(env("TT_DATA_DIR", "data"), "restaurants", slug, "tableturn.json"), false);
            st.setRestaurantName(name);
            st.load();   // creates the table secret; a new restaurant starts with an EMPTY menu
            Map<String, Object> in = new LinkedHashMap<>();
            in.put("username", adminUser); in.put("role", "OWNER"); in.put("password", adminPass);
            st.addStaff(in);   // validates username and password, then saves
            REG.put(slug, st);
        }
        return st.summary();
    }

    /** Returns summaries for all registered restaurants.
     *
     * @return restaurant summaries
     */
    public static List<Object> listRestaurants() {
        List<Object> l = new ArrayList<>();
        l.add(I.summary());
        synchronized (REG) { for (Store st : REG.values()) l.add(st.summary()); }
        return l;
    }

    /**
     * Resets an owner account password for a restaurant.
     *
     * @param slug restaurant slug
     * @param user owner username
     * @param pass new password
     * @return operation result
     */
    public static Map<String, Object> resetRestaurantAdmin(String slug, String user, String pass) {
        Store st = of(slug);
        if (st.isDefault) throw new ApiException(400, "The main restaurant uses the server passwords (TT_ADMIN_PASS)");
        user = Json.s(user).trim().toLowerCase();
        if (st.findStaffPublic(user) == null) {
            Map<String, Object> in = new LinkedHashMap<>();
            in.put("username", user); in.put("role", "ADMIN"); in.put("password", pass);
            return st.addStaff(in);
        }
        return st.setStaffPassword(user, pass);
    }

    private synchronized Map<String, Object> findStaffPublic(String u) { return findStaff(u); }

    /**
     * Returns a safe restaurant summary.
     *
     * @return restaurant summary
     */
    public synchronized Map<String, Object> summary() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("slug", slug); m.put("name", restaurantName);
        m.put("menuItems", menu.size()); m.put("orders", orders.size()); m.put("tables", tables);
        return m;
    }

    private synchronized void setRestaurantName(String name) {
        restaurantName = name;
    }

    /** The owner of the whole system (platform page) logs in with TT_PLATFORM_PASS (or the main admin password). */
    /**
     * Authenticates the platform owner.
     *
     * @param pass platform password
     * @param ip client address for rate limiting
     * @return platform session token
     */
    public Map<String, Object> platformLogin(String pass, String ip) {
        String want = env("TT_PLATFORM_PASS", users.get("admin")[0]);
        String k = "platform-ip:" + ip;
        synchronized (this) {
            guard(k);
            if (!MessageDigest.isEqual(want.getBytes(StandardCharsets.UTF_8), pass.getBytes(StandardCharsets.UTF_8))) {
                fail(k, 5, 15 * 60_000L, 5 * 60_000L);
                throw new ApiException(401, "Wrong password");
            }
            clearFails(k);
            return Map.of("token", newSession("platform", "PLATFORM", 6L * 3600_000));
        }
    }

    // ===================== config / settings =====================
    /**
     * Returns public restaurant configuration.
     *
     * @return configuration
     */
    public synchronized Map<String, Object> config() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("restaurantName", restaurantName);
        m.put("tables", tables);
        m.put("taxPercent", taxPercent);
        m.put("slug", slug);
        m.put("tagline", tagline); m.put("phone", phone); m.put("address", address); m.put("website", website);
        m.put("currency", currency);
        m.put("hasLogo", !logo.isEmpty());
        m.put("logoVer", logo.isEmpty() ? 0 : Integer.toUnsignedLong(logo.hashCode()));
        m.put("hasPamphlet", !pamphlet.isEmpty());
        m.put("pamphletVer", pamphlet.isEmpty() ? 0 : Integer.toUnsignedLong(pamphlet.hashCode()));
        m.put("prepMinutes", prepMinutes);
        m.put("openingHours", openingHours);
        m.put("restaurantOpen", restaurantOpen);
        m.put("ownerPhone", ownerPhone); m.put("supportPhone", supportPhone);
        m.put("kitchenPhone", kitchenPhone); m.put("servicePhone", servicePhone);
        Map<String, Boolean> publicMethods = new LinkedHashMap<>();
        for (Map.Entry<String, Boolean> e : paymentMethods.entrySet())
            if (e.getValue() && paymentMethodConfigured(e.getKey())) publicMethods.put(e.getKey(), true);
        m.put("paymentMethods", publicMethods);
        Map<String, String> methodAvailability = new LinkedHashMap<>();
        for (Map.Entry<String, Boolean> e : paymentMethods.entrySet()) {
            String state = !paymentMethodConfigured(e.getKey()) ? "SETUP_REQUIRED"
                    : e.getValue() ? "AVAILABLE" : "DISABLED";
            methodAvailability.put(e.getKey(), state);
        }
        m.put("paymentMethodAvailability", methodAvailability);
        Map<String, Object> wallets = new LinkedHashMap<>();
        addWalletDetails(wallets, "JAZZCASH", "JAZZCASH");
        addWalletDetails(wallets, "EASYPAISA", "EASYPAISA");
        m.put("walletPayments", wallets);
        return m;
    }

    private void addWalletDetails(Map<String, Object> wallets, String method, String prefix) {
        String number = clean(merchantValue(prefix + "_ACCOUNT_NUMBER"), 30);
        if (!paymentMethods.getOrDefault(method, false) || number.isEmpty()) return;
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("accountName", clean(merchantValue(prefix + "_ACCOUNT_NAME"), 80));
        details.put("accountNumber", number);
        details.put("instructions", clean(merchantValue(prefix + "_INSTRUCTIONS"), 200));
        wallets.put(method, details);
    }

    /**
     * Updates restaurant settings.
     *
     * @param in settings fields
     * @return updated configuration
     */
    public synchronized Map<String, Object> updateSettings(Map<String, Object> in) {
        String name = clean(in.get("restaurantName"), 50);
        double t = Json.n(in.get("tables")), tax = Json.n(in.get("taxPercent"));
        if (name.isEmpty()) throw new ApiException(400, "Restaurant name is required");
        if (!(t >= 1 && t <= MAX_TABLES) || t != Math.floor(t))
            throw new ApiException(400, "Tables must be 1 to 100");
        if (!(tax >= 0 && tax <= 30)) throw new ApiException(400, "Tax must be between 0 and 30");
        restaurantName = name;
        tables = (int) t;
        taxPercent = tax;
        // optional branding fields (older pages that only send the 3 fields above keep working)
        if (in.containsKey("tagline")) tagline = clean(in.get("tagline"), 80);
        if (in.containsKey("phone")) phone = clean(in.get("phone"), 30);
        if (in.containsKey("address")) address = clean(in.get("address"), 120);
        if (in.containsKey("website")) website = clean(in.get("website"), 80);
        if (in.containsKey("ownerPhone")) ownerPhone = clean(in.get("ownerPhone"), 30);
        if (in.containsKey("supportPhone")) supportPhone = clean(in.get("supportPhone"), 30);
        if (in.containsKey("kitchenPhone")) kitchenPhone = clean(in.get("kitchenPhone"), 30);
        if (in.containsKey("servicePhone")) servicePhone = clean(in.get("servicePhone"), 30);
        if (in.containsKey("currency")) { String c = clean(in.get("currency"), 5); currency = c.isEmpty() ? "Rs" : c; }
        if (in.containsKey("logo")) logo = MenuService.checkImage(Json.s(in.get("logo")), 700_000);
        if (in.containsKey("pamphlet")) pamphlet = MenuService.checkImage(Json.s(in.get("pamphlet")), 1_400_000);
        if (in.containsKey("prepMinutes")) {
            double pm = Json.n(in.get("prepMinutes"));
            if (!(pm >= 1 && pm <= MAX_PREPARATION_MINUTES) || pm != Math.floor(pm))
                throw new ApiException(400, "Preparation time must be 1 to 180 minutes");
            prepMinutes = (int) pm;
        }
        if (in.containsKey("openingHours")) openingHours = clean(in.get("openingHours"), 120);
        if (in.containsKey("restaurantOpen")) restaurantOpen = Json.b(in.get("restaurantOpen"));
        save();
        return config();
    }

    // ===================== menu (features 1 and 5) =====================
    /**
     * Lists the restaurant menu.
     *
     * @return menu items
     */
    public synchronized List<Object> menuList() {
        return menuService.menuList();
    }

    private List<Object> menuStorage() {
        List<Object> l = new ArrayList<>();
        for (MenuItem m : menu) l.add(m.toStorage());
        return l;
    }

    /** Accepts "" (no image) or a small data:image/... URL. */
    /**
     * Returns a menu image.
     *
     * @param id menu item identifier
     * @return MIME type and bytes
     */
    public synchronized Object[] menuImage(int id) {
        return menuService.menuImage(id);
    }

    /** Returns the restaurant logo image.
     *
     * @return MIME type and bytes
     */
    public synchronized Object[] logoImage() { return menuService.logoImage(); }

    /** Returns the restaurant menu pamphlet image.
     *
     * @return MIME type and bytes
     */
    public synchronized Object[] pamphletImage() { return menuService.pamphletImage(); }

    // ===================== estimated time =====================
    /** Normal preparation time + 2 minutes for every order that is still waiting or being cooked (max +40). */
    private int estimateMinutes() {
        int ahead = 0;
        for (Order x : orders) if (x.status.equals("PENDING") || x.status.equals("PREPARING")) ahead++;
        return prepMinutes + Math.min(ahead * 2, 40);
    }

    /**
     * Returns the current estimated preparation time.
     *
     * @return estimated minutes
     */
    public synchronized Map<String, Object> eta() { return Map.of("minutes", estimateMinutes()); }

    /** Kitchen / admin sets how many minutes from NOW the order will be ready. */
    /**
     * Updates an order's ready-time estimate.
     *
     * @param id order identifier
     * @param minutes new estimate in minutes
     * @return updated ETA
     */
    public synchronized Map<String, Object> setEta(int id, double minutes) {
        Order o = findOrder(id);
        if (o == null) throw new ApiException(404, "Order not found");
        if (!(o.status.equals("PENDING") || o.status.equals("PREPARING"))) throw new ApiException(400, "Time can only be changed while the order is being prepared");
        if (!(minutes >= 1 && minutes <= MAX_ETA_MINUTES) || minutes != Math.floor(minutes))
            throw new ApiException(400, "Minutes must be 1 to 240");
        o.etaMinutes = (int) minutes;
        o.readyBy = System.currentTimeMillis() + (long) minutes * 60_000L;
        o.updatedAt = System.currentTimeMillis();
        save();
        return o.toMap();
    }

    private MenuItem findMenu(int id) {
        for (MenuItem m : menu) if (m.id == id) return m;
        return null;
    }

    /**
     * Adds a validated menu item.
     *
     * @param in menu item fields
     * @return created menu item
     */
    public synchronized Map<String, Object> addMenu(Map<String, Object> in) {
        return menuService.addMenu(in);
    }

    /**
     * Updates a menu item.
     *
     * @param id menu item identifier
     * @param in menu fields
     * @return updated menu item
     */
    public synchronized Map<String, Object> updateMenu(int id, Map<String, Object> in) {
        return menuService.updateMenu(id, in);
    }

    /** Kitchen/admin: mark an item available or sold out (price and name stay admin-only). */
    /**
     * Changes whether an existing menu item may be ordered.
     *
     * @param id menu item identifier
     * @param available true when the item is available
     * @return updated menu item
     */
    public synchronized Map<String, Object> setAvailability(int id, boolean available) {
        return menuService.setAvailability(id, available);
    }

    /**
     * Deletes a menu item.
     *
     * @param id menu item identifier
     */
    public synchronized void deleteMenu(int id) {
        menuService.deleteMenu(id);
    }

    // ===================== orders (features 2, 3, 4) =====================
    /**
     * Creates an order from validated customer or staff input and persists it.
     *
     * <p>Preconditions: the restaurant is open, the session is valid, the order
     * type and payment method are supported, and every requested item is
     * available with a quantity from 1 to 50. For customer dine-in orders, the
     * table key must match a configured table.</p>
     *
     * <p>Postconditions: server-side menu prices and tax determine the bill;
     * the order receives a unique identifier and queue estimate; persisted
     * state and registered observers are updated exactly once.</p>
     *
     * @param in order fields and requested item quantities
     * @param se authenticated customer or staff session
     * @return the created order representation
     * @throws ApiException when a precondition is not met
     */
    public synchronized Map<String, Object> createOrder(Map<String, Object> in, Session se) {
        boolean staff = !se.role().equals("CUSTOMER");   // staff can place walk-in orders for customers
        Customer cu = null;
        if (!staff) {
            cu = findCustomer(Integer.parseInt(se.user()));
            if (cu == null) throw new ApiException(401, "Account not found, please login again");
            int open = 0;
            for (Order x : orders)
                if (x.customerId == cu.id && !x.status.equals("CANCELLED") && !(x.status.equals("COMPLETED") && x.paymentStatus.equals("PAID"))) open++;
            if (open >= 5) throw new ApiException(409, "You already have 5 open orders. Review an existing order before placing another.");
        }
        long now = System.currentTimeMillis();
        Order o = OrderFactory.create(in, cu, staff, restaurantOpen, tables, paymentMethods,
                this::paymentMethodConfigured, this::tableKeyOk, taxPercent, menu,
                nextOrderId++, now, estimateMinutes());
        orders.add(o);
        save();
        return o.toMap();
    }

    private Order findOrder(int id) {
        for (Order o : orders) if (o.id == id) return o;
        return null;
    }

    /**
     * Returns an order visible to the session.
     *
     * @param id order identifier
     * @param se authenticated session
     * @return order representation
     */
    public synchronized Map<String, Object> getOrder(int id, Session se) {
        Order o = findOrder(id);
        if (o == null) throw new ApiException(404, "Order not found");
        if (se.role().equals("CUSTOMER") && o.customerId != Integer.parseInt(se.user()))
            throw new ApiException(404, "Order not found"); // do not reveal other people's orders
        return o.toMap();
    }

    /**
     * Lists recent orders for staff.
     *
     * @return recent order representations
     */
    public synchronized List<Object> staffOrders() {
        List<Object> l = new ArrayList<>();
        for (int i = orders.size() - 1; i >= 0 && l.size() < MAX_STAFF_ORDERS; i--)
            l.add(orders.get(i).toMap());
        return l;
    }

    /** Kitchen flow: PENDING -> PREPARING -> READY -> COMPLETED. Admin may cancel an unpaid pending order. */
    /**
     * Applies an allowed order state transition for the given staff role.
     *
     * @param id order identifier
     * @param next requested status
     * @param role actor role
     * @return updated order
     */
    public synchronized Map<String, Object> setStatus(int id, String next, String role) {
        Order o = findOrder(id);
        if (o == null) throw new ApiException(404, "Order not found");
        OrderWorkflow.apply(o, next, role, System.currentTimeMillis());
        save();
        return o.toMap();
    }

    // ===================== billing + cash payment (feature 6) =====================
    /**
     * Settles an order using its configured strategy.
     *
     * @param id order identifier
     * @param received amount received
     * @return updated order
     */
    public synchronized Map<String, Object> pay(int id, double received) {
        Order o = findOrder(id);
        if (o == null) throw new ApiException(404, "Order not found");
        PaymentStrategyFactory.create(o.paymentMethod).settle(o, received);
        save();
        return o.toMap();
    }

    /** Confirm a card/online payment only after a payment gateway callback or staff verification. */
    /**
     * Records the result and reference of an externally verified payment.
     *
     * @param id order identifier
     * @param status payment status
     * @param reference verified transaction reference
     * @return updated order payment state
     */
    public synchronized Map<String, Object> confirmPayment(int id, String status, String reference) {
        Order o = findOrder(id);
        if (o == null) throw new ApiException(404, "Order not found");
        if (o.paymentStatus.equals("PAID")) throw new ApiException(409, "This order is already paid");
        if (!o.paymentMethod.equals("EASYPAISA") && !o.paymentMethod.equals("JAZZCASH"))
            throw new ApiException(400, "Card payments can only be confirmed by Stripe's signed webhook");
        status = status.toUpperCase();
        if (!status.equals("PAID") && !status.equals("FAILED") && !status.equals("PENDING"))
            throw new ApiException(400, "Invalid payment status");
        if (status.equals("PAID")) {
            String submitted = clean(o.paymentReference, 100);
            String verified = clean(reference, 100);
            if (submitted.isEmpty() || verified.isEmpty())
                throw new ApiException(400, "A submitted wallet transaction reference is required");
            if (!MessageDigest.isEqual(submitted.getBytes(StandardCharsets.UTF_8), verified.getBytes(StandardCharsets.UTF_8)))
                throw new ApiException(400, "The verified reference does not match the customer's submitted receipt reference");
        }
        o.paymentStatus = status.equals("PAID") ? "PAID" : status;
        o.paymentReference = clean(reference, 100);
        if (status.equals("PAID")) o.paidAt = o.updatedAt = System.currentTimeMillis();
        else o.updatedAt = System.currentTimeMillis();
        save();
        return o.toMap();
    }

    /**
     * Records a customer wallet transaction reference.
     *
     * @param id order identifier
     * @param session customer session
     * @param reference wallet receipt reference
     * @return updated order
     */
    public synchronized Map<String, Object> submitWalletReference(int id, Session session, String reference) {
        Order o = findOrder(id);
        if (o == null || !session.role().equals("CUSTOMER") || o.customerId != Integer.parseInt(session.user()))
            throw new ApiException(404, "Order not found");
        if (!o.paymentMethod.equals("EASYPAISA") && !o.paymentMethod.equals("JAZZCASH"))
            throw new ApiException(400, "This order does not use a mobile wallet");
        if (o.status.equals("CANCELLED") || o.paymentStatus.equals("PAID"))
            throw new ApiException(409, "This order can no longer accept a payment reference");
        String value = clean(reference, 100);
        if (value.length() < 4) throw new ApiException(400, "Enter the transaction reference from your wallet receipt");
        o.paymentReference = value;
        o.paymentStatus = "PENDING";
        o.updatedAt = System.currentTimeMillis();
        audit("customer:" + session.user(), "WALLET_REFERENCE_SUBMITTED", "ORDER-" + id, Map.of("method", o.paymentMethod));
        save();
        return o.toMap();
    }

    /**
     * Creates or reuses a Stripe checkout session.
     *
     * @param id order identifier
     * @param session customer session
     * @return checkout URL
     */
    public Map<String, Object> createStripeCheckout(int id, Session session) {
        synchronized (externalPaymentLock("checkout:" + id)) {
            String secret, baseUrl, currencyCode, previousSession;
            int attempt;
            double total;
            synchronized (this) {
                Order o = findOrder(id);
                if (o == null || !session.role().equals("CUSTOMER") || o.customerId != Integer.parseInt(session.user()))
                    throw new ApiException(404, "Order not found");
                if (!isStripePaymentMethod(o.paymentMethod))
                    throw new ApiException(400, "This order does not use Stripe payment");
                if (o.status.equals("CANCELLED") || o.paymentStatus.equals("PAID"))
                    throw new ApiException(409, "This order can no longer be paid");
                secret = clean(merchantValue("STRIPE_SECRET_KEY"), 300);
                baseUrl = clean(merchantValue("STRIPE_PUBLIC_BASE_URL"), 300);
                currencyCode = clean(merchantValue("STRIPE_CURRENCY"), 3).toLowerCase(Locale.ROOT);
                previousSession = o.paymentReference;
                total = o.total;
                attempt = o.stripeCheckoutAttempt;
            }
            if (secret.isEmpty()) throw new ApiException(400, "Stripe checkout is not configured. Contact the restaurant.");
            if (!currencyCode.matches("[a-z]{3}")) throw new ApiException(400, "The restaurant has not configured a valid Stripe currency");
            if (baseUrl.isEmpty()) throw new ApiException(400, "The restaurant has not configured its public HTTPS website URL");
            try {
                java.net.URI base = java.net.URI.create(baseUrl);
                if (!"https".equalsIgnoreCase(base.getScheme()) || base.getHost() == null
                        || base.getRawUserInfo() != null || base.getRawQuery() != null || base.getRawFragment() != null
                        || (base.getRawPath() != null && !base.getRawPath().isEmpty() && !base.getRawPath().equals("/")))
                    throw new ApiException(400, "The public website URL must be an HTTPS site origin without a query string");
            } catch (IllegalArgumentException e) {
                throw new ApiException(400, "The public website URL is invalid");
            }
            long amountMinor = stripeMinorUnits(total, currencyCode);
            if (amountMinor < 1) throw new ApiException(400, "The order total cannot be represented in the configured Stripe currency");
            String site = baseUrl.replaceAll("/+$", "");
            String restaurantQuery = isDefault ? "" : "?r=" + java.net.URLEncoder.encode(slug, StandardCharsets.UTF_8);
            String successUrl = site + "/" + restaurantQuery + (restaurantQuery.isEmpty() ? "?" : "&") + "payment=success&orderId=" + id;
            String cancelUrl = site + "/" + restaurantQuery + (restaurantQuery.isEmpty() ? "?" : "&") + "payment=cancel&orderId=" + id;
            try {
                CheckoutAttempt prepared = prepareCheckoutAttempt(id, previousSession, secret, attempt);
                if (!prepared.url().isEmpty()) return Map.of("url", prepared.url());
                attempt = prepared.attempt();
                Map<String, Object> checkout = StripeGateway.createCheckout(secret, currencyCode, amountMinor,
                    successUrl, cancelUrl, slug, id, attempt);
                synchronized (this) {
                    Order current = findOrder(id);
                    if (current == null || current.status.equals("CANCELLED") || current.paymentStatus.equals("PAID"))
                        throw new ApiException(409, "This order can no longer be paid");
                    current.paymentReference = clean(checkout.get("id"), 100);
                    current.paymentStatus = "PENDING";
                    current.updatedAt = System.currentTimeMillis();
                    save();
                }
                return Map.of("url", Json.s(checkout.get("url")));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ApiException(502, "Stripe checkout was interrupted. Please try again.");
            } catch (IOException e) {
                throw new ApiException(502, "Could not connect to Stripe. Please try again.");
            }
        }
    }

    private CheckoutAttempt prepareCheckoutAttempt(int id, String previousSession, String secret, int attempt)
            throws IOException, InterruptedException {
            if (!previousSession.isEmpty() && !previousSession.startsWith("cs_"))
                throw new ApiException(409, "This order has an unrecognized payment reference. Contact the restaurant.");
            if (previousSession.isEmpty()) {
                synchronized (this) {
                    Order current = findOrder(id);
                    if (current == null || current.status.equals("CANCELLED") || current.paymentStatus.equals("PAID"))
                        throw new ApiException(409, "This order can no longer be paid");
                    if (current.paymentReference.isEmpty() && current.stripeCheckoutAttempt == 0) {
                        current.stripeCheckoutAttempt = 1;
                        current.updatedAt = System.currentTimeMillis();
                        save();
                    }
                    return new CheckoutAttempt(current.stripeCheckoutAttempt, "");
                }
            }

            Map<String, Object> existing = StripeGateway.getCheckout(secret, previousSession);
            if (existing == null)
                throw new ApiException(502, "Could not verify the previous Stripe checkout. Contact the restaurant before retrying.");
            String checkoutStatus = Json.s(existing.get("status"));
            if (checkoutStatus.equals("open")) {
                if (Json.s(existing.get("url")).isEmpty())
                    throw new ApiException(502, "Stripe returned an invalid checkout session");
                synchronized (this) {
                    Order current = findOrder(id);
                    if (current == null || current.status.equals("CANCELLED") || current.paymentStatus.equals("PAID"))
                        throw new ApiException(409, "This order can no longer be paid");
                    if (previousSession.equals(current.paymentReference))
                        return new CheckoutAttempt(attempt, Json.s(existing.get("url")));
                }
            }
            if (checkoutStatus.equals("complete")) {
                if (Json.s(existing.get("payment_status")).equals("paid")) {
                    synchronized (this) {
                        Order current = findOrder(id);
                        if (current != null && previousSession.equals(current.paymentReference))
                            confirmStripeWebhook(Map.of("type", "checkout.session.completed",
                                "data", Map.of("object", existing)));
                    }
                    throw new ApiException(409, "Stripe has completed this payment. Refresh the order status.");
                }
                return resetFailedCheckoutAttempt(id, previousSession);
            }
            if (checkoutStatus.equals("expired"))
                return resetExpiredCheckoutAttempt(id, previousSession);
            throw new ApiException(502, "Stripe returned an unexpected checkout status. Contact the restaurant.");
        }

    private CheckoutAttempt resetFailedCheckoutAttempt(int id, String previousSession) {
            synchronized (this) {
                Order current = findOrder(id);
                if (current == null || !previousSession.equals(current.paymentReference))
                    throw new ApiException(409, "The checkout session changed. Please try again.");
                if (!current.paymentStatus.equals("FAILED"))
                    throw new ApiException(409, "This Stripe payment is still processing. Wait for confirmation before retrying.");
                return resetCheckoutAttempt(current);
            }
        }

    private CheckoutAttempt resetExpiredCheckoutAttempt(int id, String previousSession) {
            synchronized (this) {
                Order current = findOrder(id);
                if (current == null || current.status.equals("CANCELLED") || current.paymentStatus.equals("PAID"))
                    throw new ApiException(409, "This order can no longer be paid");
                if (!previousSession.equals(current.paymentReference))
                    throw new ApiException(409, "The checkout session changed. Please try again.");
                return resetCheckoutAttempt(current);
            }
        }

    private CheckoutAttempt resetCheckoutAttempt(Order order) {
            order.paymentReference = "";
            order.stripeCheckoutAttempt++;
            order.updatedAt = System.currentTimeMillis();
            save();
            return new CheckoutAttempt(order.stripeCheckoutAttempt, "");
        }

    private record CheckoutAttempt(int attempt, String url) {}

    /**
     * Applies a verified Stripe event.
     *
     * @param event verified Stripe event
     * @return acknowledgement
     */
    public synchronized Map<String, Object> confirmStripeWebhook(Map<String, Object> event) {
        String type = Json.s(event.get("type"));
        if (type.equals("refund.updated")) return confirmStripeRefundWebhook(event);
        if (!type.equals("checkout.session.completed") && !type.equals("checkout.session.async_payment_succeeded")
                && !type.equals("checkout.session.async_payment_failed"))
            return Map.of("received", true);
        Map<String, Object> data = StripeGateway.object(event.get("data"));
        Map<String, Object> checkout = StripeGateway.object(data.get("object"));
        Map<String, Object> metadata = StripeGateway.object(checkout.get("metadata"));
        int orderId;
        try { orderId = Integer.parseInt(Json.s(metadata.get("order_id"))); }
        catch (NumberFormatException e) { throw new ApiException(400, "Stripe event is missing its order reference"); }
        if (!slug.equals(Json.s(metadata.get("restaurant_slug")))) throw new ApiException(400, "Stripe event restaurant does not match");
        Order o = findOrder(orderId);
        if (o == null || !o.paymentReference.equals(Json.s(checkout.get("id"))))
            return Map.of("received", true);
        if (!isStripePaymentMethod(o.paymentMethod))
            throw new ApiException(400, "Stripe event does not match a Stripe order");
        if (o.paymentStatus.equals("PAID")) return Map.of("received", true);
        String status = Json.s(checkout.get("payment_status"));
        if (type.equals("checkout.session.async_payment_failed")) {
            o.paymentStatus = "FAILED";
        } else {
            long amount = Math.round(Json.n0(checkout.get("amount_total")));
            String currencyCode = clean(merchantValue("STRIPE_CURRENCY"), 3).toLowerCase(Locale.ROOT);
            if (!status.equals("paid")) return Map.of("received", true);
            if (amount != stripeMinorUnits(o.total, currencyCode)
                    || !currencyCode.equals(Json.s(checkout.get("currency")).toLowerCase(Locale.ROOT)))
                throw new ApiException(400, "Stripe payment amount, currency or status does not match this order");
            o.paymentStatus = "PAID";
            o.paidAt = System.currentTimeMillis();
        }
        o.updatedAt = System.currentTimeMillis();
        save();
        return Map.of("received", true);
    }

    private Map<String, Object> confirmStripeRefundWebhook(Map<String, Object> event) {
        Map<String, Object> data = StripeGateway.object(event.get("data"));
        Map<String, Object> refund = StripeGateway.object(data.get("object"));
        Map<String, Object> metadata = StripeGateway.object(refund.get("metadata"));
        String refundId = Json.s(metadata.get("tableturn_refund_id"));
        Map<String, Object> record = null;
        for (Map<String, Object> candidate : refunds)
            if (refundId.equals(Json.s(candidate.get("id")))) { record = candidate; break; }
        if (record == null || Json.n0(record.get("orderId")) != Json.n0(metadata.get("tableturn_order_id"))
                || !Json.s(record.get("stripeRefundId")).equals(Json.s(refund.get("id"))))
            return Map.of("received", true);
        if (!"PROCESSING".equals(Json.s(record.get("status")))) return Map.of("received", true);
        String status = Json.s(refund.get("status"));
        if (status.equals("succeeded")) {
            int orderId = (int) Json.n0(record.get("orderId"));
            Order order = findOrder(orderId);
            String currencyCode = clean(merchantValue("STRIPE_CURRENCY"), 3).toLowerCase(Locale.ROOT);
            if (order == null || Math.round(Json.n0(refund.get("amount"))) != stripeMinorUnits(Json.n0(record.get("amount")), currencyCode)
                    || !currencyCode.equals(Json.s(refund.get("currency")).toLowerCase(Locale.ROOT)))
                throw new ApiException(400, "Stripe refund amount or currency does not match the refund request");
            refundPayment(orderId, Json.n0(record.get("amount")));
            record.put("status", "REFUNDED");
            record.put("completedAt", System.currentTimeMillis());
        } else if (status.equals("failed") || status.equals("canceled")) {
            record.put("status", "FAILED");
        } else {
            return Map.of("received", true);
        }
        record.put("updatedAt", System.currentTimeMillis());
        audit("stripe", "REFUND_" + status.toUpperCase(Locale.ROOT), refundId, Map.of("status", record.get("status")));
        save();
        return Map.of("received", true);
    }

    private static long stripeMinorUnits(double amount, String currencyCode) {
        Set<String> zeroDecimal = Set.of("bif","clp","djf","gnf","jpy","kmf","krw","mga","pyg",
            "rwf","ugx","vnd","vuv","xaf","xof","xpf");
        Set<String> threeDecimal = Set.of("bhd","jod","kwd","omr","tnd");
        int exponent = zeroDecimal.contains(currencyCode) ? 0 : threeDecimal.contains(currencyCode) ? 3 : 2;
        double scaled = amount * Math.pow(10, exponent);
        long minor = Math.round(scaled);
        if (!Double.isFinite(scaled) || Math.abs(scaled - minor) > 0.0001)
            throw new ApiException(400, "The order total cannot be represented in the configured Stripe currency");
        return minor;
    }

    /**
     * Verifies and processes a Stripe webhook.
     *
     * @param payload raw request payload
     * @param signature Stripe signature header
     * @return acknowledgement
     */
    public Map<String, Object> processStripeWebhook(String payload, String signature) {
        String secret;
        synchronized (this) { secret = clean(merchantValue("STRIPE_WEBHOOK_SECRET"), 300); }
        if (secret.isEmpty()) throw new ApiException(400, "Stripe webhook signing secret is not configured");
        Map<String, Object> event = StripeGateway.verifiedEvent(payload, signature, secret);
        if ("refund.updated".equals(Json.s(event.get("type")))) {
            Map<String, Object> data = StripeGateway.object(event.get("data"));
            Map<String, Object> refund = StripeGateway.object(data.get("object"));
            String refundId = Json.s(StripeGateway.object(refund.get("metadata")).get("tableturn_refund_id"));
            synchronized (externalPaymentLock("refund:" + refundId)) {
                synchronized (this) { return confirmStripeWebhook(event); }
            }
        }
        synchronized (this) { return confirmStripeWebhook(event); }
    }

    /**
     * Records a payment refund.
     *
     * @param id order identifier
     * @param amount refundable amount
     * @return updated order
     */
    public synchronized Map<String, Object> refundPayment(int id, double amount) {
        Order o = findOrder(id);
        if (o == null) throw new ApiException(404, "Order not found");
        if (!o.paymentStatus.equals("PAID") && !o.paymentStatus.equals("PARTIALLY_REFUNDED"))
            throw new ApiException(400, "Only a paid order can be refunded");
        if (!(amount > 0 && amount <= o.total - o.refundedAmount + 0.0001))
            throw new ApiException(400, "Refund amount exceeds the remaining refundable amount");
        o.refundedAmount = r2(o.refundedAmount + amount);
        o.paymentStatus = o.refundedAmount + 0.0001 >= o.total ? "REFUNDED" : "PARTIALLY_REFUNDED";
        o.updatedAt = System.currentTimeMillis();
        save();
        return o.toMap();
    }

    /**
     * Builds restaurant reports.
     *
     * @param filters report filters
     * @return report values
     */
    public synchronized Map<String, Object> reports(Map<String, String> filters) {
        return reportingService.reports(filters);
    }

    // ===================== complete payment management =====================
    /**
     * Returns payment method configuration.
     *
     * @return payment methods and configuration state
     */
    public synchronized Map<String, Object> paymentMethods() {
        return paymentConfigurationService.paymentMethods();
    }

    private boolean paymentMethodConfigured(String method) {
        return paymentConfigurationService.paymentMethodConfigured(method);
    }

    private static boolean isStripePaymentMethod(String method) {
        return method.equals("DEBIT_CARD") || method.equals("CREDIT_CARD") || method.equals("ONLINE");
    }

    /**
     * Enables or disables a payment method.
     *
     * @param method payment method
     * @param enabled desired state
     * @param actor staff username
     * @return updated payment methods
     */
    public synchronized Map<String, Object> setPaymentMethod(String method, boolean enabled, String actor) {
        return paymentConfigurationService.setPaymentMethod(method, enabled, actor);
    }

    /**
     * Lists filtered payment transactions.
     *
     * @param filters search and status filters
     * @return transaction rows
     */
    public synchronized List<Object> transactions(Map<String, String> filters) {
        return reportingService.transactions(filters);
    }

    /**
     * Returns aggregate payment values.
     *
     * @return payment overview
     */
    public synchronized Map<String, Object> paymentOverview() {
        return reportingService.paymentOverview();
    }

    /**
     * Returns merchant settings with secret values hidden.
     *
     * @return merchant settings view
     */
    public synchronized Map<String, Object> merchantSettingsView() {
        return paymentConfigurationService.merchantSettingsView();
    }

    /**
     * Updates merchant and payment provider settings.
     *
     * @param in settings fields
     * @param actor staff username
     * @return updated settings view
     */
    public synchronized Map<String, Object> updateMerchantSettings(Map<String, Object> in, String actor) {
        return paymentConfigurationService.updateMerchantSettings(in, actor);
    }

    /**
     * Requests a refund for a paid order.
     *
     * @param orderId order identifier
     * @param amount requested amount
     * @param reason refund reason
     * @param actor requester
     * @return refund request
     */
    public synchronized Map<String, Object> requestRefund(int orderId, double amount, String reason, String actor) {
        Order o = findOrder(orderId);
        if (o == null) throw new ApiException(404, "Order not found");
        reason = clean(reason, 300);
        if (reason.isEmpty()) throw new ApiException(400, "A reason is required for a refund request");
        if (!o.paymentStatus.equals("PAID") && !o.paymentStatus.equals("PARTIALLY_REFUNDED"))
            throw new ApiException(400, "Only paid transactions can be refunded");
        double reserved = 0;
        for (Map<String, Object> r : refunds)
            if (Json.n0(r.get("orderId")) == orderId
                    && List.of("PENDING", "REQUESTED", "APPROVED", "PROCESSING", "FAILED").contains(Json.s(r.get("status"))))
                reserved += Json.n0(r.get("amount"));
        if (!(amount > 0 && amount <= o.total - o.refundedAmount - reserved + 0.0001))
            throw new ApiException(400, "Refund amount exceeds the remaining refundable amount");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", "RF-" + orderId + "-" + (refunds.size() + 1));
        r.put("orderId", orderId); r.put("amount", r2(amount)); r.put("reason", reason);
        r.put("paymentMethod", o.paymentMethod);
        r.put("customerId", o.customerId); r.put("customerName", o.customerName);
        r.put("status", "PENDING"); r.put("createdAt", System.currentTimeMillis());
        refunds.add(r);
        audit(actor, "REFUND_REQUESTED", "ORDER-" + orderId, Map.of("amount", amount));
        save();
        return r;
    }

    /**
     * Approves, rejects or completes a refund.
     *
     * @param refundId refund identifier
     * @param action APPROVE, REJECT or COMPLETE
     * @param actor staff username
     * @param decisionReason required rejection reason
     * @return updated refund
     */
    public Map<String, Object> processRefund(String refundId, String action, String actor, String decisionReason) {
        action = action.toUpperCase(Locale.ROOT);
        if (action.equals("COMPLETE")) {
            boolean stripePayment;
            synchronized (this) {
                Map<String, Object> refund = findRefund(refundId);
                if (refund == null) throw new ApiException(404, "Refund not found");
                if (!"APPROVED".equals(Json.s(refund.get("status"))))
                    throw new ApiException(400, "Refund must be approved first");
                Order order = findOrder((int) Json.n0(refund.get("orderId")));
                if (order == null) throw new ApiException(404, "Order not found");
                stripePayment = isStripePaymentMethod(order.paymentMethod);
            }
            if (stripePayment) return completeStripeRefund(refundId, actor);
            synchronized (this) {
                Map<String, Object> refund = findRefund(refundId);
                if (refund == null || !"APPROVED".equals(Json.s(refund.get("status"))))
                    throw new ApiException(409, "Refund is not awaiting completion");
                int orderId = (int) Json.n0(refund.get("orderId"));
                refundPayment(orderId, Json.n0(refund.get("amount")));
                refund.put("status", "REFUNDED");
                refund.put("completedAt", System.currentTimeMillis());
                refund.put("updatedAt", System.currentTimeMillis());
                audit(actor, "REFUND_COMPLETE", refundId, Map.of("status", refund.get("status")));
                save();
                return refund;
            }
        }
        synchronized (this) {
            Map<String, Object> refund = findRefund(refundId);
            if (refund == null) throw new ApiException(404, "Refund not found");
            String status = Json.s(refund.get("status"));
            String reason = clean(decisionReason, 300);
            if (!action.equals("COMPLETE") && action.equals("REJECT") && reason.isEmpty())
                throw new ApiException(400, "A reason is required to reject a refund");
            if (action.equals("APPROVE")) {
                if (!status.equals("PENDING") && !status.equals("REQUESTED")) throw new ApiException(409, "Refund is not awaiting approval");
                refund.put("status", "APPROVED");
            } else if (action.equals("REJECT")) {
                if (!status.equals("PENDING") && !status.equals("REQUESTED")) throw new ApiException(409, "Refund is not awaiting approval");
                refund.put("status", "REJECTED");
            } else throw new ApiException(400, "Action must be APPROVE, REJECT or COMPLETE");
            long now = System.currentTimeMillis();
            refund.put("decisionReason", reason); refund.put("admin", actor);
            refund.put("decisionAt", now); refund.put("updatedAt", now);
            audit(actor, "REFUND_" + action, refundId, Map.of("status", refund.get("status")));
            save();
            return refund;
        }
    }

    private Map<String, Object> completeStripeRefund(String refundId, String actor) {
        synchronized (externalPaymentLock("refund:" + refundId)) {
            String secret, sessionId, currencyCode;
            int orderId;
            double amount;
            synchronized (this) {
                Map<String, Object> refund = findRefund(refundId);
                if (refund == null) throw new ApiException(404, "Refund not found");
                if (!"APPROVED".equals(Json.s(refund.get("status"))))
                    throw new ApiException(409, "Refund is not awaiting completion");
                orderId = (int) Json.n0(refund.get("orderId"));
                amount = Json.n0(refund.get("amount"));
                Order order = findOrder(orderId);
                if (order == null) throw new ApiException(404, "Order not found");
                secret = clean(merchantValue("STRIPE_SECRET_KEY"), 300);
                sessionId = order.paymentReference;
                currencyCode = clean(merchantValue("STRIPE_CURRENCY"), 3).toLowerCase(Locale.ROOT);
            }
            if (secret.isEmpty()) throw new ApiException(400, "Stripe is not configured for refunds");
            String providerRefundId, providerStatus;
            try {
                Map<String, Object> checkout = StripeGateway.getCheckout(secret, sessionId);
                String paymentIntent = checkout == null ? "" : Json.s(checkout.get("payment_intent"));
                if (paymentIntent.isEmpty()) throw new ApiException(400, "Stripe payment intent is unavailable for this order");
                Map<String, Object> result = StripeGateway.createRefund(secret, paymentIntent,
                    stripeMinorUnits(amount, currencyCode), String.valueOf(orderId), refundId);
                providerRefundId = Json.s(result.get("id"));
                providerStatus = Json.s(result.get("status"));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ApiException(502, "Stripe refund was interrupted. Check Stripe before retrying.");
            } catch (IOException e) {
                throw new ApiException(502, "Could not connect to Stripe. Check the refund status in Stripe before retrying.");
            }
            synchronized (this) {
                Map<String, Object> refund = findRefund(refundId);
                if (refund == null || !"APPROVED".equals(Json.s(refund.get("status"))))
                    throw new ApiException(409, "Refund state changed while Stripe was processing");
                refund.put("stripeRefundId", providerRefundId);
                if (providerStatus.equals("succeeded")) {
                    refundPayment(orderId, amount);
                    refund.put("status", "REFUNDED");
                    refund.put("completedAt", System.currentTimeMillis());
                } else if (providerStatus.equals("pending") || providerStatus.equals("requires_action")) {
                    refund.put("status", "PROCESSING");
                } else {
                    refund.put("status", "FAILED");
                }
                refund.put("updatedAt", System.currentTimeMillis());
                audit(actor, "REFUND_COMPLETE", refundId, Map.of("status", refund.get("status")));
                save();
                return refund;
            }
        }
    }

    private Map<String, Object> findRefund(String id) {
        for (Map<String, Object> refund : refunds)
            if (id.equals(refund.get("id"))) return refund;
        return null;
    }

    /**
     * Lists refund requests for staff.
     *
     * @return refund records
     */
    public synchronized List<Object> refundList() {
        List<Object> result = new ArrayList<>();
        for (Map<String, Object> refund : refunds) {
            Map<String, Object> row = new LinkedHashMap<>(refund);
            if ("REQUESTED".equals(row.get("status"))) row.put("status", "PENDING");
            if ("COMPLETED".equals(row.get("status"))) row.put("status", "REFUNDED");
            Order order = findOrder((int) Json.n0(row.get("orderId")));
            if (order != null) {
                row.put("customerName", order.customerName);
                row.put("customerPhone", order.phone);
            }
            result.add(row);
        }
        return result;
    }

    private void audit(String actor, String action, String target, Map<String, Object> details) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", "AUD-" + (auditLogs.size() + 1));
        row.put("actor", actor); row.put("action", action); row.put("target", target);
        row.put("details", details); row.put("createdAt", System.currentTimeMillis());
        auditLogs.add(row);
        while (auditLogs.size() > MAX_AUDIT_LOGS) auditLogs.remove(0);
    }
    /**
     * Returns audit log entries.
     *
     * @return audit entries
     */
    public synchronized List<Object> auditLogs() { return new ArrayList<Object>(auditLogs); }

    // ===================== helpers =====================
    private static double r2(double x) { return Math.round(x * 100.0) / 100.0; }

    private static long parseDate(String value, boolean endOfDay) {
        try {
            java.time.LocalDate d = java.time.LocalDate.parse(value);
            java.time.Instant instant = endOfDay
                ? d.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().minusMillis(1)
                : d.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant();
            return instant.toEpochMilli();
        } catch (Exception e) { return endOfDay ? Long.MAX_VALUE : 0; }
    }

    private static String clean(Object o, int max) {
        String s = Json.s(o).replaceAll("\\p{Cntrl}", " ").trim();
        return s.length() > max ? s.substring(0, max) : s;
    }

    // ===================== saving / loading =====================
    private synchronized void save() {
        try {
            Path parent = file.getParent();
            if (parent != null) Files.createDirectories(parent);
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("restaurantName", restaurantName);
            root.put("tables", tables);
            root.put("taxPercent", taxPercent);
            root.put("tagline", tagline); root.put("phone", phone); root.put("address", address);
            root.put("website", website); root.put("currency", currency); root.put("logo", logo);
            root.put("pamphlet", pamphlet); root.put("prepMinutes", prepMinutes);
            root.put("openingHours", openingHours); root.put("restaurantOpen", restaurantOpen);
            root.put("paymentMethods", new LinkedHashMap<Object, Object>(paymentMethods));
            root.put("merchantSettings", merchantSettings);
            root.put("refunds", refunds);
            root.put("feedback", feedback);
            root.put("conversations", conversations);
            root.put("ownerPhone", ownerPhone); root.put("supportPhone", supportPhone);
            root.put("kitchenPhone", kitchenPhone); root.put("servicePhone", servicePhone);
            root.put("auditLogs", auditLogs);
            root.put("nextMenuId", nextMenuId);
            root.put("nextOrderId", nextOrderId);
            root.put("nextCustomerId", nextCustomerId);
            root.put("tableSecret", tableSecret);
            root.put("staff", new ArrayList<Object>(staffAcc));
            List<Object> lc = new ArrayList<>();
            for (Customer c : customers) lc.add(c.toStorage());
            root.put("customers", lc);
            root.put("menu", menuStorage());
            List<Object> lo = new ArrayList<>();
            for (Order o : orders) lo.add(o.toStorage());
            root.put("orders", lo);
            Path tmp = Paths.get(file + ".tmp");
            Files.writeString(tmp, Json.stringify(root), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            changeRevision++;
            notifyAll();
            notifyObservers();
        } catch (IOException e) {
            throw new PersistenceException("Could not save restaurant data to " + file, e);
        }
    }

    @SuppressWarnings("unchecked")
    /**
     * Loads restaurant state and initializes derived values.
     */
    public synchronized void load() {
        try {
            if (Files.exists(file)) {
                Map<String, Object> root = (Map<String, Object>) Json.parse(Files.readString(file, StandardCharsets.UTF_8));
                restaurantName = Json.s(root.getOrDefault("restaurantName", restaurantName));
                tables = (int) Json.n0(root.getOrDefault("tables", tables));
                taxPercent = Json.n0(root.getOrDefault("taxPercent", taxPercent));
                tagline = Json.s(root.getOrDefault("tagline", "")); phone = Json.s(root.getOrDefault("phone", ""));
                address = Json.s(root.getOrDefault("address", "")); website = Json.s(root.getOrDefault("website", ""));
                currency = Json.s(root.getOrDefault("currency", "Rs")); if (currency.isEmpty()) currency = "Rs";
                logo = Json.s(root.getOrDefault("logo", ""));
                pamphlet = Json.s(root.getOrDefault("pamphlet", ""));
                prepMinutes = (int) Json.n0(root.getOrDefault("prepMinutes", 15)); if (prepMinutes < 1) prepMinutes = 15;
                openingHours = Json.s(root.getOrDefault("openingHours", ""));
                restaurantOpen = Json.b(root.getOrDefault("restaurantOpen", true));
                ownerPhone = Json.s(root.getOrDefault("ownerPhone", ""));
                supportPhone = Json.s(root.getOrDefault("supportPhone", ""));
                kitchenPhone = Json.s(root.getOrDefault("kitchenPhone", ""));
                servicePhone = Json.s(root.getOrDefault("servicePhone", ""));
                Object pm = root.get("paymentMethods");
                if (pm instanceof Map) for (Object k : ((Map<?, ?>) pm).keySet())
                    paymentMethods.put(String.valueOf(k), Json.b(((Map<?, ?>) pm).get(k)));
                Object ms = root.get("merchantSettings");
                if (ms instanceof Map) for (Object k : ((Map<?, ?>) ms).keySet())
                    merchantSettings.put(String.valueOf(k), Json.s(((Map<?, ?>) ms).get(k)));
                Object rs = root.get("refunds");
                if (rs instanceof List) for (Object x : (List<?>) rs) refunds.add((Map<String, Object>) x);
                Object fs = root.get("feedback");
                if (fs instanceof List) for (Object x : (List<?>) fs) feedback.add((Map<String, Object>) x);
                Object cs = root.get("conversations");
                if (cs instanceof List) for (Object x : (List<?>) cs) conversations.add((Map<String, Object>) x);
                Object al = root.get("auditLogs");
                if (al instanceof List) for (Object x : (List<?>) al) auditLogs.add((Map<String, Object>) x);
                nextMenuId = (int) Json.n0(root.getOrDefault("nextMenuId", 1));
                nextOrderId = (int) Json.n0(root.getOrDefault("nextOrderId", 1001));
                nextCustomerId = (int) Json.n0(root.getOrDefault("nextCustomerId", 1));
                tableSecret = Json.s(root.getOrDefault("tableSecret", ""));
                for (Object x : (List<?>) root.getOrDefault("staff", List.of())) staffAcc.add((Map<String, Object>) x);
                for (Object x : (List<?>) root.getOrDefault("customers", List.of())) customers.add(Customer.fromMap((Map<String, Object>) x));
                for (Object x : (List<?>) root.getOrDefault("menu", List.of())) menu.add(MenuItem.fromMap((Map<String, Object>) x));
                for (Object x : (List<?>) root.getOrDefault("orders", List.of())) orders.add(Order.fromMap((Map<String, Object>) x));
            }
        } catch (Exception e) {
            throw new PersistenceException("Could not read restaurant data from " + file
                    + "; refusing to overwrite it", e);
        }
        applyMerchantEnvironment();
        boolean dirty = false;
        if (tableSecret.isEmpty()) { tableSecret = hex(randomBytes(24)); dirty = true; }
        for (Map.Entry<String, Boolean> method : paymentMethods.entrySet()) {
            if (method.getValue() && !paymentMethodConfigured(method.getKey())) {
                method.setValue(false);
                dirty = true;
            }
        }
        if (menu.isEmpty() && isDefault && !Files.exists(file)) {
            seedMenu();
            pamphlet = loadDefaultPamphlet();
            dirty = true;
        }
        if (dirty) save();
    }

    private void seed(String name, String cat, double price, String icon, String desc) {
        MenuItem m = new MenuItem();
        m.id = nextMenuId++; m.name = name; m.category = cat; m.price = price; m.icon = icon; m.description = desc;
        menu.add(m);
    }

    private void seedMenu() {
        String[] pizzaSizes = {"Small", "Medium", "Large", "XL"};
        double[] specialPrices = {599, 1150, 1650, 2399};
        for (String name : new String[]{"Chaudhary Special", "Malai Boti", "Delux Pizza", "Steak Supreme", "Chef's Special"})
            seedVariants(name, "Special Pizza", pizzaSizes, specialPrices, "🍕");

        String[] squareSizes = {"Small", "Medium", "Large"};
        double[] squarePrices = {659, 1460, 1999};
        seedVariants("Chaudhary Special", "Square Special", squareSizes, squarePrices, "🍕");
        seedVariants("Malai Boti", "Square Special", squareSizes, squarePrices, "🍕");
        seedVariants("Bihari Kabab", "Square Special", squareSizes,
            new double[]{759, 1610, 2249}, "🍕", "Stuffed kabab in edges square; includes size surcharge");

        double[] traditionalPrices = {556, 1399, 1489, 2299};
        for (String name : new String[]{"Chicken Tikka", "Chicken Fajita", "Fajita Sicilion",
                "Chicken Supreme", "Euro", "Cheese Lover", "Veggie Lover"})
            seedVariants(name, "Traditional Pizza", pizzaSizes, traditionalPrices, "🍕");
    }

    private void seedVariants(String name, String category, String[] sizes, double[] prices, String icon) {
        seedVariants(name, category, sizes, prices, icon, "");
    }

    private void seedVariants(String name, String category, String[] sizes, double[] prices, String icon, String description) {
        for (int i = 0; i < sizes.length; i++)
            seed(name + " (" + sizes[i] + ")", category, prices[i], icon,
                description.isEmpty() ? "Size: " + sizes[i] : "Size: " + sizes[i] + ". " + description);
    }

    private String loadDefaultPamphlet() {
        Path image = Paths.get(env("TT_WEB_DIR", "web"), "chaudhary-pizza-menu.png");
        try {
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(Files.readAllBytes(image));
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Could not load default pizza menu pamphlet from " + image, e);
            return "";
        }
    }
}
