package tableturn;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingUtilities;

/** Web server + REST API. Port: command-line argument, else PORT environment variable (hosting), else 8080. */
public class Main {
    private static final Logger LOGGER = Logger.getLogger(Main.class.getName());
    static final Path WEB = Paths.get(System.getenv("TT_WEB_DIR") == null ? "web" : System.getenv("TT_WEB_DIR")).toAbsolutePath().normalize();

    /**
     * Starts the web server or, with {@code --swing}, the desktop staff dashboard.
     *
     * @param args optional port number or the Swing dashboard switch
     * @throws Exception when server startup fails
     */
    public static void main(String[] args) throws Exception {
        if (args.length == 1 && "--swing".equals(args[0])) {
            Store.I.load();
            Store.loadAll();
            SwingUtilities.invokeLater(() -> new StaffSwingApp().setVisible(true));
            return;
        }
        String envPort = System.getenv("PORT");
        int port = args.length > 0 ? Integer.parseInt(args[0]) : envPort != null && !envPort.isBlank() ? Integer.parseInt(envPort.trim()) : 8080;
        Store.I.load();
        Store.loadAll();
        Store.I.startAutoSave();
        Runtime.getRuntime().addShutdownHook(new Thread(Store.I::stopAutoSave, "tableturn-autosave-shutdown"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", Main::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        LOGGER.log(Level.INFO, "==========================================");
        LOGGER.log(Level.INFO, "TableTurn is running on port {0}", port);
        if (Store.HOSTED) {
            LOGGER.log(Level.INFO, "Mode: HOSTED (public internet)");
        } else {
            LOGGER.log(Level.INFO, "Customer: http://localhost:{0}/", port);
            LOGGER.log(Level.INFO, "Staff: http://localhost:{0}/staff.html", port);
            LOGGER.log(Level.INFO, "Phone: http://{0}:{1}/ (same WiFi)", new Object[]{lanIp(), port});
        }
        LOGGER.log(Level.INFO, "Platform: {0}/platform.html",
                Store.HOSTED ? "" : "http://localhost:" + port);
        for (String n : Store.I.startupNotes) LOGGER.log(Level.INFO, n);
        LOGGER.log(Level.INFO, "==========================================");
    }

    static String lanIp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses()))
                    if (a instanceof java.net.Inet4Address) return a.getHostAddress();
            }
        } catch (Exception e) {
            LOGGER.log(Level.FINE, "Could not enumerate network interfaces", e);
        }
        return "localhost";
    }

    // ------------------------------------------------------------------
    static void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            if (path.startsWith("/api/img/")) {   // food photos and logo (cached by the browser)
                Store st = storeFor(ex);
                String[] q = path.substring(9).split("/");
                Object[] img = q[0].equals("logo") ? st.logoImage() : q[0].equals("pamphlet") ? st.pamphletImage() : q[0].equals("menu") && q.length == 2 ? st.menuImage(id(q[1])) : null;
                if (img == null) throw new ApiException(404, "Not found");
                ex.getResponseHeaders().set("Cache-Control", "public, max-age=3600");
                ex.getResponseHeaders().set("Content-Type", (String) img[0]);
                ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
                byte[] data = (byte[]) img[1];
                ex.sendResponseHeaders(200, data.length);
                ex.getResponseBody().write(data);
            } else if (path.startsWith("/api/")) {
                Object result = api(ex, ex.getRequestMethod(), path);
                send(ex, 200, "application/json; charset=utf-8", Json.stringify(result).getBytes(StandardCharsets.UTF_8));
            } else {
                staticFile(ex, path);
            }
        } catch (ApiException e) {
            send(ex, e.code, "application/json; charset=utf-8", Json.stringify(Map.of("error", e.getMessage())).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Unhandled HTTP server failure", e);
            send(ex, 500, "application/json; charset=utf-8", "{\"error\":\"Server error\"}".getBytes(StandardCharsets.UTF_8));
        } finally {
            ex.close();
        }
    }

    // ------------------------------------------------------------------
    static Object api(HttpExchange ex, String m, String path) throws IOException {
        String[] p = path.substring(5).split("/");
        boolean get = m.equals("GET"), post = m.equals("POST"), put = m.equals("PUT"), del = m.equals("DELETE");
        Store s = storeFor(ex);

        switch (p[0]) {
            case "platform": // owner of the whole system: create restaurants, each with its own menu / QR / staff
                if (post && p.length == 2 && p[1].equals("login")) return Store.I.platformLogin(Json.s(body(ex).get("password")), ip(ex));
                platformAuth(ex);
                if (get && p.length == 2 && p[1].equals("restaurants")) return Store.listRestaurants();
                if (post && p.length == 2 && p[1].equals("restaurants")) {
                    Map<String, Object> b = body(ex);
                    return Store.createRestaurant(Json.s(b.get("name")), Json.s(b.get("slug")), Json.s(b.get("adminUser")), Json.s(b.get("adminPass")));
                }
                if (post && p.length == 2 && p[1].equals("reset")) {
                    Map<String, Object> b = body(ex);
                    return Store.resetRestaurantAdmin(Json.s(b.get("slug")), Json.s(b.get("adminUser")), Json.s(b.get("adminPass")));
                }
                break;

            case "health": // for hosting health checks
                if (get) return Map.of("ok", true);
                break;

            case "events":
                if (get && p.length == 1) {
                    auth(ex, "CUSTOMER", "OWNER", "ADMIN", "KITCHEN", "MANAGER", "CASHIER", "SUPPORT", "STAFF", "WAITER", "DELIVERY");
                    Map<String, String> q = query(ex);
                    long since = parseLong(q.get("since"), -1);
                    long waitMs = Math.max(0, Math.min(20_000, parseLong(q.get("wait"), 20_000)));
                    try {
                        long revision = s.awaitChange(since, waitMs);
                        return Map.of("revision", revision, "changed", revision > since);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new ApiException(503, "Live update wait was interrupted");
                    }
                }
                break;

            case "qr-base":
                if (get) {
                    boolean behindProxy = Store.HOSTED
                            || ex.getRequestHeaders().getFirst("X-Forwarded-Host") != null
                            || ex.getRequestHeaders().getFirst("X-Forwarded-Proto") != null
                            || ex.getRequestHeaders().getFirst("CF-Connecting-IP") != null;
                    if (behindProxy) {
                        String host = ex.getRequestHeaders().getFirst("X-Forwarded-Host");
                        if (host == null || host.isBlank()) host = ex.getRequestHeaders().getFirst("Host");
                        String proto = ex.getRequestHeaders().getFirst("X-Forwarded-Proto");
                        if (proto == null || proto.isBlank()) proto = "https";
                        if (host == null || host.isBlank()) throw new ApiException(400, "Public host is unavailable");
                        return Map.of("baseUrl", proto + "://" + host);
                    }
                    return Map.of("baseUrl", "http://" + lanIp() + ":" + ex.getLocalAddress().getPort());
                }
                break;

            case "table": // customer page checks that a table QR is genuine
                if (get) {
                    Map<String, String> q = query(ex);
                    return s.checkTable(q.getOrDefault("no", ""), q.getOrDefault("k", ""));
                }
                break;

            case "config":
                if (get) return s.config();
                break;

            case "eta": // estimated waiting time for a new order
                if (get) return s.eta();
                break;

            case "menu": // public menu for customers (QR menu)
                if (get && p.length == 1) return s.menuList();
                break;

            case "login":
                if (post) {
                    Map<String, Object> b = body(ex);
                    return s.login(Json.s(b.get("username")).trim(), Json.s(b.get("password")), ip(ex));
                }
                break;

            case "logout":
                if (post) { String t = token(ex); if (t != null) s.logout(t); return Map.of("ok", true); }
                break;

            case "customer": // customer accounts
                if (post && p.length == 2 && p[1].equals("signup")) return s.signup(body(ex), ip(ex));
                if (post && p.length == 2 && p[1].equals("login")) {
                    Map<String, Object> b = body(ex);
                    return s.customerLogin(Json.s(b.get("phone")), Json.s(b.get("password")), ip(ex));
                }
                if (get && p.length == 2 && p[1].equals("me")) return s.customerMe(auth(ex, "CUSTOMER"));
                if (get && p.length == 2 && p[1].equals("orders")) return s.customerOrders(auth(ex, "CUSTOMER"));
                if (get && p.length == 2 && p[1].equals("refunds")) return s.customerRefunds(auth(ex, "CUSTOMER"));
                if (post && p.length == 2 && p[1].equals("refunds")) return s.customerRefundRequest(body(ex), auth(ex, "CUSTOMER"));
                if (get && p.length == 2 && p[1].equals("notifications")) return s.customerNotifications(auth(ex, "CUSTOMER"));
                if (get && p.length == 2 && p[1].equals("feedback")) return s.customerFeedback(auth(ex, "CUSTOMER"));
                if (post && p.length == 2 && p[1].equals("feedback")) return s.submitFeedback(body(ex), auth(ex, "CUSTOMER"));
                if (post && p.length == 2 && p[1].equals("password")) {
                    Store.Session se = auth(ex, "CUSTOMER");
                    Map<String, Object> b = body(ex);
                    return s.changePassword(se, Json.s(b.get("oldPassword")), Json.s(b.get("newPassword")));
                }
                break;

            case "chat":
                if (get && p.length == 1) return s.listChats(auth(ex, "CUSTOMER"));
                if (post && p.length == 1) {
                    Map<String, Object> b = body(ex);
                    return s.postChatMessage("", Json.s(b.get("message")), Json.s(b.get("department")),
                        (int) Json.n0(b.get("orderId")), auth(ex, "CUSTOMER"));
                }
                if (post && p.length == 3 && p[2].equals("messages")) {
                    Map<String, Object> b = body(ex);
                    Store.Session se = auth(ex, "CUSTOMER", "OWNER", "ADMIN", "MANAGER", "KITCHEN", "SUPPORT", "STAFF", "WAITER", "DELIVERY", "CASHIER");
                    return s.postChatMessage(p[1], Json.s(b.get("message")), "", 0, se);
                }
                break;

            case "payment":
                if (post && p.length == 2 && p[1].equals("webhook")) {
                    byte[] raw = ex.getRequestBody().readNBytes((1 << 20) + 1);
                    if (raw.length > (1 << 20)) throw new ApiException(413, "Webhook payload is too large");
                    return s.processStripeWebhook(new String(raw, StandardCharsets.UTF_8),
                        ex.getRequestHeaders().getFirst("Stripe-Signature"));
                }
                break;

            case "orders": // customer side
                if (post && p.length == 1) return s.createOrder(body(ex), auth(ex, "CUSTOMER"));
                if (post && p.length == 3 && p[2].equals("checkout"))
                    return s.createStripeCheckout(id(p[1]), auth(ex, "CUSTOMER"));
                if (post && p.length == 3 && p[2].equals("payment-reference"))
                    return s.submitWalletReference(id(p[1]), auth(ex, "CUSTOMER"), Json.s(body(ex).get("reference")));
                if (get && p.length == 2) return s.getOrder(id(p[1]), auth(ex, "CUSTOMER", "ADMIN", "KITCHEN", "MANAGER", "CASHIER"));
                break;

            case "staff": // kitchen + admin
                if (get && p.length == 2 && p[1].equals("orders")) {
                    auth(ex, "ADMIN", "KITCHEN", "MANAGER", "CASHIER");
                    return s.staffOrders();
                }
                if (get && p.length == 2 && p[1].equals("feedback")) {
                    return s.feedbackList(auth(ex, "OWNER", "ADMIN", "MANAGER", "KITCHEN", "SUPPORT", "STAFF", "WAITER", "DELIVERY", "CASHIER"));
                }
                if (post && p.length == 3 && p[1].equals("feedback") && p[2].equals("insights")) {
                    auth(ex, "OWNER", "ADMIN");
                    return s.feedbackInsights();
                }
                if (post && p.length == 4 && p[1].equals("feedback") && p[3].equals("reply")) {
                    Store.Session se = auth(ex, "OWNER", "ADMIN", "MANAGER", "KITCHEN", "SUPPORT", "STAFF", "WAITER", "DELIVERY", "CASHIER");
                    return s.replyFeedback(p[2], Json.s(body(ex).get("reply")), se);
                }
                if (post && p.length == 4 && p[1].equals("feedback") && p[3].equals("status")) {
                    Store.Session se = auth(ex, "OWNER", "ADMIN", "MANAGER", "KITCHEN", "SUPPORT", "STAFF", "WAITER", "DELIVERY", "CASHIER");
                    return s.updateFeedbackStatus(p[2], Json.s(body(ex).get("status")), se);
                }
                if (get && p.length == 2 && p[1].equals("chats"))
                    return s.listChats(auth(ex, "OWNER", "ADMIN", "MANAGER", "KITCHEN", "SUPPORT", "STAFF", "WAITER", "DELIVERY", "CASHIER"));
                if (post && p.length == 4 && p[1].equals("chats") && p[3].equals("draft")) {
                    Store.Session se = auth(ex, "OWNER", "ADMIN", "MANAGER", "KITCHEN",
                            "SUPPORT", "STAFF", "WAITER", "DELIVERY", "CASHIER");
                    return s.chatReplyDraft(p[2], se);
                }
                if (post && p.length == 4 && p[1].equals("orders") && p[3].equals("status")) {
                    Store.Session se = auth(ex, "ADMIN", "KITCHEN", "MANAGER");
                    return s.setStatus(id(p[2]), Json.s(body(ex).get("status")), se.role());
                }
                if (post && p.length == 2 && p[1].equals("orders")) // walk-in order placed by staff
                    return s.createOrder(body(ex), auth(ex, "ADMIN", "KITCHEN", "MANAGER", "CASHIER"));
                if (post && p.length == 4 && p[1].equals("menu") && p[3].equals("availability")) {
                    auth(ex, "ADMIN", "KITCHEN", "MANAGER");
                    return s.setAvailability(id(p[2]), Json.b(body(ex).get("available")));
                }
                if (post && p.length == 4 && p[1].equals("orders") && p[3].equals("eta")) {
                    auth(ex, "ADMIN", "KITCHEN", "MANAGER");
                    return s.setEta(id(p[2]), Json.n(body(ex).get("minutes")));
                }
                if (post && p.length == 4 && p[1].equals("orders") && p[3].equals("pay")) {
                    auth(ex, "ADMIN", "KITCHEN", "MANAGER", "CASHIER");
                    return s.pay(id(p[2]), Json.n(body(ex).get("received")));
                }
                if (post && p.length == 4 && p[1].equals("orders") && p[3].equals("payment")) {
                    auth(ex, "ADMIN", "CASHIER");
                    Map<String, Object> b = body(ex);
                    return s.confirmPayment(id(p[2]), Json.s(b.get("status")), Json.s(b.get("reference")));
                }
                if (post && p.length == 4 && p[1].equals("orders") && p[3].equals("refund")) {
                    auth(ex, "ADMIN");
                    return s.refundPayment(id(p[2]), Json.n(body(ex).get("amount")));
                }
                break;

            case "admin": // admin-only management, with explicit role-specific operational endpoints
                if (get && p.length == 2 && p[1].equals("qr")) {
                    auth(ex, "ADMIN", "KITCHEN", "MANAGER");
                    return s.qrTokens();
                }
                if (get && p.length == 2 && p[1].equals("reports")) {
                    auth(ex, "ADMIN", "MANAGER");
                    return s.reports(query(ex));
                }
                if (post && p.length == 3 && p[1].equals("reports")
                        && p[2].equals("insights")) {
                    auth(ex, "ADMIN", "MANAGER");
                    return s.reportInsights(query(ex));
                }
                if (post && p.length == 2 && p[1].equals("refunds")) {
                    Store.Session se = auth(ex, "ADMIN", "MANAGER");
                    Map<String, Object> b = body(ex);
                    return s.requestRefund((int) Json.n0(b.get("orderId")), Json.n0(b.get("amount")), Json.s(b.get("reason")), se.user());
                }
                auth(ex, "ADMIN");
                if (p.length >= 2 && p[1].equals("menu")) {
                    if (post && p.length == 3 && p[2].equals("description")) {
                        Map<String, Object> b = body(ex);
                        return s.suggestMenuDescription(
                                Json.s(b.get("name")), Json.s(b.get("category")));
                    }
                    if (post && p.length == 2) return s.addMenu(body(ex));
                    if (put && p.length == 3) return s.updateMenu(id(p[2]), body(ex));
                    if (del && p.length == 3) { s.deleteMenu(id(p[2])); return Map.of("ok", true); }
                }
                if (post && p.length == 2 && p[1].equals("settings")) return s.updateSettings(body(ex));
                if (get && p.length == 2 && p[1].equals("payments")) return s.paymentOverview();
                if (get && p.length == 2 && p[1].equals("payment-methods")) return s.paymentMethods();
                if (post && p.length == 2 && p[1].equals("payment-methods")) {
                    Map<String, Object> b = body(ex);
                    Store.Session se = auth(ex, "ADMIN");
                    return s.setPaymentMethod(Json.s(b.get("method")), Json.b(b.get("enabled")), se.user());
                }
                if (get && p.length == 2 && p[1].equals("transactions")) return s.transactions(query(ex));
                if (get && p.length == 2 && p[1].equals("merchant")) return s.merchantSettingsView();
                if (post && p.length == 2 && p[1].equals("merchant")) {
                    Store.Session se = auth(ex, "ADMIN");
                    return s.updateMerchantSettings(body(ex), se.user());
                }
                if (get && p.length == 2 && p[1].equals("refunds")) return s.refundList();
                if (post && p.length == 4 && p[1].equals("refunds") && p[3].equals("process")) {
                    Store.Session se = auth(ex, "ADMIN");
                    Map<String, Object> b = body(ex);
                    return s.processRefund(p[2], Json.s(b.get("action")), se.user(), Json.s(b.get("reason")));
                }
                if (get && p.length == 2 && p[1].equals("audit")) return s.auditLogs();
                if (get && p.length == 2 && p[1].equals("customers")) return s.adminCustomers();
                if (get && p.length == 2 && p[1].equals("staff")) return s.adminStaff();
                if (post && p.length == 2 && p[1].equals("staff")) return s.addStaff(body(ex));
                if (post && p.length == 4 && p[1].equals("staff") && p[3].equals("password")) return s.setStaffPassword(p[2], Json.s(body(ex).get("password")));
                if (del && p.length == 3 && p[1].equals("staff")) return s.deleteStaff(p[2]);
                if (post && p.length == 3 && p[1].equals("qr") && p[2].equals("rotate")) return s.rotateQrKeys();
                if (post && p.length == 4 && p[1].equals("customers") && p[3].equals("reset")) return s.resetCustomerPassword(id(p[2]));
                break;

            default:
        }
        throw new ApiException(404, "Not found");
    }

    /** Client IP. Behind a hosting proxy the last X-Forwarded-For entry is the one the proxy added. */
    static String ip(HttpExchange ex) {
        String x = ex.getRequestHeaders().getFirst("X-Forwarded-For");
        if (x != null && !x.isBlank()) {
            String[] parts = x.split(",");
            return parts[parts.length - 1].trim();
        }
        return ex.getRemoteAddress().getAddress().getHostAddress();
    }

    static Map<String, String> query(HttpExchange ex) {
        Map<String, String> m = new HashMap<>();
        String q = ex.getRequestURI().getRawQuery();
        if (q == null) return m;
        for (String kv : q.split("&")) {
            int i = kv.indexOf('=');
            if (i < 0) continue;
            try {
                m.put(java.net.URLDecoder.decode(kv.substring(0, i), StandardCharsets.UTF_8),
                      java.net.URLDecoder.decode(kv.substring(i + 1), StandardCharsets.UTF_8));
            } catch (IllegalArgumentException badParam) {
                LOGGER.log(Level.WARNING, "Skipping badly encoded query parameter", badParam);
            }
        }
        return m;
    }

    /** Which restaurant this request is for: header X-Restaurant, or ?r=name in the address (default = main restaurant). */
    static Store storeFor(HttpExchange ex) {
        String r = ex.getRequestHeaders().getFirst("X-Restaurant");
        if (r == null || r.isBlank()) r = query(ex).get("r");
        return Store.of(r);
    }

    static void platformAuth(HttpExchange ex) {
        String h = ex.getRequestHeaders().getFirst("Authorization");
        if (h == null || !h.startsWith("Bearer ")) throw new ApiException(401, "Please login first");
        Store.Session se = Store.I.session(h.substring(7).trim());
        if (se == null || !se.role().equals("PLATFORM")) throw new ApiException(401, "Session expired, please login again");
    }

    static String token(HttpExchange ex) {
        String h = ex.getRequestHeaders().getFirst("Authorization");
        return h != null && h.startsWith("Bearer ") ? h.substring(7).trim() : null;
    }

    static Store.Session auth(HttpExchange ex, String... roles) {
        String h = ex.getRequestHeaders().getFirst("Authorization");
        if (h == null || !h.startsWith("Bearer ")) throw new ApiException(401, "Please login first");
        Store.Session se = storeFor(ex).session(h.substring(7).trim());
        if (se == null) throw new ApiException(401, "Session expired, please login again");
        if (!Arrays.asList(roles).contains(se.role())) throw new ApiException(403, "You do not have permission");
        return se;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> body(HttpExchange ex) throws IOException {
        byte[] raw = ex.getRequestBody().readNBytes((2 << 20) + 1);
        if (raw.length > (2 << 20)) throw new ApiException(413, "Request body is too large");
        String txt = new String(raw, StandardCharsets.UTF_8);
        try {
            Object o = Json.parse(txt);
            if (o instanceof Map) return (Map<String, Object>) o;
        } catch (RuntimeException badJson) {
            LOGGER.log(Level.WARNING, "Request body is not valid JSON", badJson);
        }
        throw new ApiException(400, "Invalid request data");
    }

    static int id(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { throw new ApiException(404, "Not found"); }
    }

    static long parseLong(String value, long fallback) {
        try { return value == null ? fallback : Long.parseLong(value); }
        catch (NumberFormatException e) { return fallback; }
    }

    // ------------------------------------------------------------------
    static void staticFile(HttpExchange ex, String path) throws IOException {
        staticFile(ex, path, WEB);
    }

    static void staticFile(HttpExchange ex, String path, Path webRoot) throws IOException {
        if (!ex.getRequestMethod().equals("GET")) {
            send(ex, 405, "text/plain; charset=utf-8",
                    "Method not allowed".getBytes(StandardCharsets.UTF_8));
            return;
        }
        if (path.equals("/")) path = "/index.html";
        Path root = webRoot.toAbsolutePath().normalize();
        Path f = root.resolve(path.substring(1)).normalize();
        if (!f.startsWith(root)) {
            send(ex, 404, "text/plain; charset=utf-8", "404 - Page not found".getBytes(StandardCharsets.UTF_8));
            return;
        }
        if (Files.isRegularFile(f)) {
            send(ex, 200, contentType(f), Files.readAllBytes(f));
            return;
        }
        String resourcePath = "/web/" + root.relativize(f).toString().replace('\\', '/');
        try (InputStream resource = Main.class.getResourceAsStream(resourcePath)) {
            if (resource == null) {
                send(ex, 404, "text/plain; charset=utf-8",
                        "404 - Page not found".getBytes(StandardCharsets.UTF_8));
                return;
            }
            send(ex, 200, contentType(f), resource.readAllBytes());
        }
    }

    private static String contentType(Path file) {
        Path fileName = file.getFileName();
        if (fileName == null) return "application/octet-stream";
        String name = fileName.toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".html")) return "text/html; charset=utf-8";
        if (name.endsWith(".css")) return "text/css; charset=utf-8";
        if (name.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".png")) return "image/png";
        return "application/octet-stream";
    }

    static void send(HttpExchange ex, int code, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        ex.getResponseHeaders().set("X-Frame-Options", "DENY");
        ex.getResponseHeaders().set("Referrer-Policy", "same-origin");
        ex.sendResponseHeaders(code, body.length);
        ex.getResponseBody().write(body);
    }
}
