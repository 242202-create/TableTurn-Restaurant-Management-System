package tableturn;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Exercises HTTP routing, authentication, serialization and static-file behavior.
 */
public class MainApiIntegrationTest {
    private HttpServer server;
    private HttpClient client;
    private String baseUrl;
    private Path dataBackup;

    @Before
    public void startServer() throws Exception {
        Store.I.load();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", Main::handle);
        server.start();
        client = HttpClient.newHttpClient();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @After
    public void stopServer() throws Exception {
        if (server != null) server.stop(0);
        if (dataBackup != null) {
            Path data = Paths.get("data", "tableturn.json");
            Files.copy(dataBackup, data, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(dataBackup);
        }
    }

    @Test
    public void publicRoutesAndStaticFilesReturnExpectedResponses() throws Exception {
        assertTrue(!Main.lanIp().isBlank());
        assertEquals(200, get("/api/health").statusCode());
        assertEquals(200, get("/api/config").statusCode());
        assertEquals(200, get("/api/eta").statusCode());
        assertEquals(200, get("/api/menu").statusCode());
        assertEquals(200, get("/api/qr-base").statusCode());
        assertEquals(200, get("/").statusCode());
        assertEquals(404, get("/missing-page").statusCode());
        assertEquals(400, get("/api/table?no=999&k=bad").statusCode());
        assertEquals(404, get("/api/not-a-route").statusCode());

        HttpResponse<String> method = client.send(HttpRequest.newBuilder(URI.create(baseUrl + "/"))
                .POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(405, method.statusCode());

        Path emptyWebRoot = Files.createTempDirectory("tableturn-empty-web");
        HttpServer packagedAssetServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            packagedAssetServer.createContext("/", exchange ->
                    Main.staticFile(exchange, exchange.getRequestURI().getPath(), emptyWebRoot));
            packagedAssetServer.start();
            HttpResponse<String> packagedPage = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:"
                            + packagedAssetServer.getAddress().getPort() + "/"))
                            .GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, packagedPage.statusCode());
            assertTrue(packagedPage.body().contains("<html"));
        } finally {
            packagedAssetServer.stop(0);
            Files.delete(emptyWebRoot);
        }
    }

    @Test
    public void staffAuthenticationAndProtectedRoutesWork() throws Exception {
        String password = System.getenv("TT_ADMIN_PASS");
        if (password == null || password.isBlank()) password = "admin123";
        HttpResponse<String> login = request("POST", "/api/login",
                Json.stringify(Map.of("username", "admin", "password", password)));
        assertEquals(200, login.statusCode());
        String token = Json.s(((Map<?, ?>) Json.parse(login.body())).get("token"));
        assertTrue(!token.isEmpty());

        assertEquals(200, authenticatedGet("/api/events?wait=0", token).statusCode());
        assertEquals(200, authenticatedGet("/api/staff/orders", token).statusCode());
        assertEquals(200, authenticatedGet("/api/staff/feedback", token).statusCode());
        assertEquals(200, authenticatedGet("/api/staff/chats", token).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/reports", token).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/payments", token).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/payment-methods", token).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/transactions", token).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/merchant", token).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/refunds", token).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/audit", token).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/customers", token).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/staff", token).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/qr", token).statusCode());

        assertEquals(200, request("POST", "/api/logout", "{}", token).statusCode());
        assertEquals(401, authenticatedGet("/api/staff/orders", token).statusCode());
    }

    @Test
    public void invalidAuthenticationAndRequestBodiesAreHandled() throws Exception {
        assertEquals(401, get("/api/staff/orders").statusCode());
        assertEquals(401, request("POST", "/api/staff/feedback/insights", "{}").statusCode());
        assertEquals(401, request("POST", "/api/staff/chats/CH-1/draft", "{}").statusCode());
        assertEquals(401, request("POST", "/api/admin/reports/insights", "{}").statusCode());
        assertEquals(401, request("POST", "/api/admin/menu/description", "{}").statusCode());
        assertEquals(401, request("POST", "/api/login",
                Json.stringify(Map.of("username", "admin", "password", "wrong"))).statusCode());
        assertEquals(400, request("POST", "/api/login", "{").statusCode());
        assertEquals(400, request("POST", "/api/customer/signup", "{}").statusCode());
        assertEquals(404, get("/api/orders/not-a-number").statusCode());
    }

    @Test
    public void invalidMainPortIsRejectedBeforeServerStartup() throws Exception {
        try {
            Main.main(new String[]{"-1"});
            org.junit.Assert.fail("Expected invalid port failure");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("port"));
        }
    }

    @Test
    public void platformRoutesAndAuthorizationAreHandled() throws Exception {
        assertEquals(401, get("/api/platform/restaurants").statusCode());
        assertEquals(401, request("POST", "/api/platform/login",
                Json.stringify(Map.of("password", "wrong"))).statusCode());

        String password = System.getenv("TT_PLATFORM_PASS");
        if (password == null || password.isBlank()) {
            password = System.getenv("TT_ADMIN_PASS");
            if (password == null || password.isBlank()) password = "admin123";
        }
        HttpResponse<String> login = request("POST", "/api/platform/login",
                Json.stringify(Map.of("password", password)));
        assertEquals(200, login.statusCode());
        String token = Json.s(((Map<?, ?>) Json.parse(login.body())).get("token"));
        assertEquals(200, authenticatedGet("/api/platform/restaurants", token).statusCode());
        assertEquals(400, request("POST", "/api/platform/restaurants",
                Json.stringify(Map.of("name", "", "slug", "bad", "adminUser", "owner",
                        "adminPass", "owner123")), token).statusCode());
        assertEquals(404, request("POST", "/api/platform/reset",
                Json.stringify(Map.of("slug", "missing", "adminUser", "owner",
                        "adminPass", "owner123")), token).statusCode());
    }

    @Test
    public void endToEndApiMutationWorkflowIsHandled() throws Exception {
        backupData();
        String adminPassword = System.getenv("TT_ADMIN_PASS");
        if (adminPassword == null || adminPassword.isBlank()) adminPassword = "admin123";
        String adminToken = login("admin", adminPassword);

        HttpResponse<String> menuResponse = request("POST", "/api/admin/menu",
                Json.stringify(Map.of("name", "Test Pizza", "price", 500.0,
                        "category", "Main", "available", true)), adminToken);
        assertEquals(200, menuResponse.statusCode());
        int menuId = ((Number) ((Map<?, ?>) Json.parse(menuResponse.body())).get("id")).intValue();

        assertEquals(200, request("PUT", "/api/admin/menu/" + menuId,
                Json.stringify(Map.of("name", "Test Pizza", "price", 550.0,
                        "category", "Main", "available", true)), adminToken).statusCode());
        assertEquals(200, request("POST", "/api/admin/settings",
                Json.stringify(Map.of("restaurantName", "API Test Restaurant",
                        "tables", 10.0, "taxPercent", 5.0)), adminToken).statusCode());
        assertEquals(200, request("POST", "/api/admin/merchant",
                Json.stringify(Map.of("JAZZCASH_ACCOUNT_NAME", "API Seller",
                        "JAZZCASH_ACCOUNT_NUMBER", "03001112233",
                        "JAZZCASH_INSTRUCTIONS", "Exact amount")), adminToken).statusCode());
        assertEquals(200, request("POST", "/api/admin/payment-methods",
                Json.stringify(Map.of("method", "JAZZCASH", "enabled", true)),
                adminToken).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/merchant", adminToken).statusCode());
        assertEquals(200, request("POST", "/api/admin/staff",
                Json.stringify(Map.of("username", "apimanager", "role", "MANAGER",
                        "password", "manager123")), adminToken).statusCode());
        assertEquals(200, request("POST", "/api/admin/staff/apimanager/password",
                Json.stringify(Map.of("password", "manager456")), adminToken).statusCode());
        String managerToken = login("apimanager", "manager456");
        assertEquals(403, request("POST", "/api/staff/feedback/insights", "{}",
                managerToken).statusCode());

        HttpResponse<String> signup = request("POST", "/api/customer/signup",
                Json.stringify(Map.of("name", "API Customer", "phone", "03009998877",
                        "password", "customer123")));
        assertEquals(200, signup.statusCode());
        String customerToken = Json.s(((Map<?, ?>) Json.parse(signup.body())).get("token"));
        assertEquals(200, authenticatedGet("/api/customer/me", customerToken).statusCode());
        assertEquals(200, authenticatedGet("/api/customer/orders", customerToken).statusCode());
        assertEquals(200, authenticatedGet("/api/customer/refunds", customerToken).statusCode());
        assertEquals(200, authenticatedGet("/api/customer/notifications", customerToken).statusCode());
        assertEquals(200, authenticatedGet("/api/customer/feedback", customerToken).statusCode());

        HttpResponse<String> orderResponse = request("POST", "/api/orders",
                Json.stringify(Map.of("type", "PARCEL", "paymentMethod", "CASH",
                        "items", java.util.List.of(Map.of("itemId", menuId, "qty", 1)))), customerToken);
        assertEquals(200, orderResponse.statusCode());
        int orderId = ((Number) ((Map<?, ?>) Json.parse(orderResponse.body())).get("id")).intValue();

        HttpResponse<String> walletOrderResponse = request("POST", "/api/orders",
                Json.stringify(Map.of("type", "PARCEL", "paymentMethod", "JAZZCASH",
                        "items", java.util.List.of(Map.of("itemId", menuId, "qty", 1)))),
                customerToken);
        assertEquals(200, walletOrderResponse.statusCode());
        int walletOrderId = ((Number) ((Map<?, ?>) Json.parse(walletOrderResponse.body())).get("id"))
                .intValue();
        assertEquals(200, request("POST", "/api/orders/" + walletOrderId + "/payment-reference",
                Json.stringify(Map.of("reference", "API-TXN-123")), customerToken).statusCode());
        assertEquals(200, request("POST", "/api/staff/orders/" + walletOrderId + "/payment",
                Json.stringify(Map.of("status", "PAID", "reference", "API-TXN-123")),
                adminToken).statusCode());

        assertEquals(200, request("POST", "/api/staff/orders/" + orderId + "/status",
                Json.stringify(Map.of("status", "ACCEPTED")), adminToken).statusCode());
        assertEquals(200, request("POST", "/api/staff/orders/" + orderId + "/status",
                Json.stringify(Map.of("status", "PREPARING")), adminToken).statusCode());
        assertEquals(200, request("POST", "/api/staff/orders/" + orderId + "/eta",
                Json.stringify(Map.of("minutes", 30)), adminToken).statusCode());
        assertEquals(200, request("POST", "/api/staff/orders/" + orderId + "/status",
                Json.stringify(Map.of("status", "READY")), adminToken).statusCode());
        assertEquals(200, request("POST", "/api/staff/orders/" + orderId + "/pay",
                Json.stringify(Map.of("received", 600)), adminToken).statusCode());
        assertEquals(200, request("POST", "/api/staff/orders/" + orderId + "/status",
                Json.stringify(Map.of("status", "COMPLETED")), adminToken).statusCode());

        assertEquals(200, request("POST", "/api/customer/feedback",
                Json.stringify(Map.of("orderId", orderId, "type", "FOOD", "itemId", menuId,
                        "rating", 5, "quality", 5, "taste", 5, "quantity", 5,
                        "presentation", 5, "price", 5, "review", "Great")), customerToken).statusCode());
        assertEquals(200, request("POST", "/api/chat",
                Json.stringify(Map.of("message", "Help", "department", "GENERAL",
                        "orderId", orderId)), customerToken).statusCode());
        assertEquals(200, authenticatedGet("/api/chat", customerToken).statusCode());

        HttpResponse<String> refundRequest = request("POST", "/api/customer/refunds",
                Json.stringify(Map.of("orderId", orderId, "amount", 50, "reason", "Wrong item")),
                customerToken);
        assertEquals(200, refundRequest.statusCode());
        String refundId = Json.s(((Map<?, ?>) Json.parse(refundRequest.body())).get("id"));
        assertEquals(200, request("POST", "/api/admin/refunds/" + refundId + "/process",
                Json.stringify(Map.of("action", "APPROVE")), adminToken).statusCode());
        assertEquals(200, request("POST", "/api/admin/refunds/" + refundId + "/process",
                Json.stringify(Map.of("action", "COMPLETE")), adminToken).statusCode());

        assertEquals(200, authenticatedGet("/api/admin/reports?from=2020-01-01&to=2030-01-01",
                adminToken).statusCode());
        assertEquals(200, authenticatedGet("/api/admin/transactions?status=REFUNDED",
                adminToken).statusCode());
        assertEquals(200, request("POST", "/api/customer/password",
                Json.stringify(Map.of("oldPassword", "customer123", "newPassword", "customer456")),
                customerToken).statusCode());
        assertEquals(200, request("POST", "/api/customer/login",
                Json.stringify(Map.of("phone", "03009998877", "password", "customer456")))
                .statusCode());
        assertEquals(401, request("POST", "/api/customer/login",
                Json.stringify(Map.of("phone", "03009998877", "password", "wrong")))
                .statusCode());
        assertEquals(200, request("POST", "/api/admin/qr/rotate", "{}", adminToken).statusCode());
        assertEquals(200, request("DELETE", "/api/admin/staff/apimanager", "{}",
                adminToken).statusCode());
        assertEquals(200, request("DELETE", "/api/admin/menu/" + menuId, "{}",
                adminToken).statusCode());
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(baseUrl + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> authenticatedGet(String path, String token) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Authorization", "Bearer " + token).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> request(String method, String path, String body) throws Exception {
        return request(method, path, body, null);
    }

    private HttpResponse<String> request(String method, String path, String body, String token)
            throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return client.send(builder.method(method, HttpRequest.BodyPublishers.ofString(
                body, StandardCharsets.UTF_8)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private String login(String username, String password) throws Exception {
        HttpResponse<String> response = request("POST", "/api/login",
                Json.stringify(Map.of("username", username, "password", password)));
        assertEquals(200, response.statusCode());
        return Json.s(((Map<?, ?>) Json.parse(response.body())).get("token"));
    }

    private void backupData() throws Exception {
        Path data = Paths.get("data", "tableturn.json");
        if (!Files.exists(data)) return;
        dataBackup = Files.createTempFile("tableturn-data-", ".json");
        Files.copy(data, dataBackup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
}
