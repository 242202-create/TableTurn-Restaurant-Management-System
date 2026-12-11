package tableturn;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Verifies Groq AI data minimization and API handling without external network access.
 */
public class GroqAiServiceTest {
    @Test
    public void emptyRestaurantFeedbackReturnsWithoutRequiringApiKey() {
        Store store = new Store("insights-test",
                Path.of("target", "test-data", "insights-test.json"), false);
        Map<String, Object> result = store.feedbackInsights();
        assertEquals(0, result.get("reviewCount"));
        assertTrue(Json.s(result.get("summary")).contains("no customer feedback"));
    }

    @Test
    public void sendsOnlyReviewTypeAndRatingToGroq() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8));
            byte[] response = "{\"choices\":[{\"message\":{\"content\":\"Positive food feedback.\"}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            GroqAiService service = service(server, "test-secret");
            Map<String, Object> input = Map.of("type", "FOOD", "rating", 5,
                    "review", "Fresh and delicious", "customerName", "Private Customer",
                    "orderId", 991, "customerId", 27);

            Map<String, Object> result = service.summarizeFeedback(List.of(input));
            Map<?, ?> payload = (Map<?, ?>) Json.parse(requestBody.get());

            assertEquals("Bearer test-secret", authorization.get());
            assertEquals("test-model", payload.get("model"));
            assertEquals(600.0, ((Number) payload.get("max_completion_tokens")).doubleValue(), 0.0);
            assertTrue(requestBody.get().contains("Fresh and delicious"));
            assertFalse(requestBody.get().contains("Private Customer"));
            assertFalse(requestBody.get().contains("orderId"));
            assertFalse(requestBody.get().contains("customerId"));
            assertEquals("Positive food feedback.", result.get("summary"));
            assertEquals(1, result.get("reviewCount"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void missingKeyFailsExplicitlyAndEmptyFeedbackDoesNotCallProvider() {
        GroqAiService service = new GroqAiService(HttpClient.newHttpClient(),
                URI.create("http://127.0.0.1:1/chat"), "", "test-model");
        Map<String, Object> emptyResult = service.summarizeFeedback(List.of());
        assertEquals(0, emptyResult.get("reviewCount"));

        try {
            service.summarizeFeedback(List.of(Map.of("review", "Helpful staff", "rating", 4,
                    "type", "SERVICE")));
            fail("Expected missing API key to be reported");
        } catch (ApiException expected) {
            assertEquals(503, expected.code);
            assertTrue(expected.getMessage().contains("run-groq.bat"));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void requestIsBoundedToThirtyReviewsAndFiveHundredCharactersEach() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8));
            byte[] response = "{\"choices\":[{\"message\":{\"content\":\"Summary\"}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            List<Map<String, Object>> input = IntStream.range(0, 35)
                    .mapToObj(index -> Map.<String, Object>of("type", "SERVICE",
                            "rating", 4, "review", "R".repeat(600), "customerId", index))
                    .toList();
            service(server, "test-secret").summarizeFeedback(input);

            Map<String, Object> payload = (Map<String, Object>) Json.parse(requestBody.get());
            List<Map<String, Object>> messages = (List<Map<String, Object>>) payload.get("messages");
            List<Map<String, Object>> forwarded = (List<Map<String, Object>>) Json.parse(
                    Json.s(messages.get(1).get("content")));
            assertEquals(30, forwarded.size());
            assertEquals(500, Json.s(forwarded.get(0).get("review")).length());
            assertFalse(Json.stringify(forwarded).contains("customerId"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void providerFailureAndMalformedResponseAreMappedToGatewayErrors() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat", exchange -> {
            byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(503, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            try {
                service(server, "test-secret").summarizeFeedback(reviews());
                fail("Expected provider error");
            } catch (ApiException expected) {
                assertEquals(502, expected.code);
                assertTrue(expected.getMessage().contains("HTTP 503"));
            }
        } finally {
            server.stop(0);
        }

        HttpServer malformed = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        malformed.createContext("/chat", exchange -> {
            byte[] response = "not-json".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        malformed.start();
        try {
            service(malformed, "test-secret").summarizeFeedback(reviews());
            fail("Expected malformed provider response");
        } catch (ApiException expected) {
            assertEquals(502, expected.code);
        } finally {
            malformed.stop(0);
        }
    }

    @Test
    public void retiredModelErrorExplainsHowToResolveNotFoundResponse() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat", exchange -> {
            byte[] response = "{\"error\":{\"message\":\"model retired\"}}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(404, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            try {
                service(server, "test-secret").summarizeFeedback(reviews());
                fail("Expected retired model error");
            } catch (ApiException expected) {
                assertEquals(502, expected.code);
                assertTrue(expected.getMessage().contains("test-model"));
                assertTrue(expected.getMessage().contains("openai/gpt-oss-120b"));
            }
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void menuDescriptionSuggestionSendsOnlyNameAndCategory() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = newSuccessServer(requestBody, "Creamy soup with fresh vegetables.");
        try {
            GroqAiService service = service(server, "test-secret", "openai/gpt-oss-120b");
            Map<String, Object> result = service
                    .suggestMenuDescription("Vegetable Soup", "Starters");
            Map<?, ?> payload = (Map<?, ?>) Json.parse(requestBody.get());

            assertEquals("Creamy soup with fresh vegetables.", result.get("description"));
            assertEquals("openai/gpt-oss-120b", result.get("model"));
            assertEquals("low", payload.get("reasoning_effort"));
            assertEquals("hidden", payload.get("reasoning_format"));
            assertEquals(400.0,
                    ((Number) payload.get("max_completion_tokens")).doubleValue(), 0.0);
            assertTrue(requestBody.get().contains("Vegetable Soup"));
            assertTrue(requestBody.get().contains("Starters"));
            assertFalse(requestBody.get().contains("customer"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void reportSummarySendsOnlyAggregateReportMetrics() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = newSuccessServer(requestBody, "Sales were steady this week.");
        try {
            Map<String, Object> report = Map.of(
                    "totalOrders", 10, "totalSales", 5000.0,
                    "topItems", Map.of("Soup", 4), "customerPhone", "03001234567");
            Map<String, Object> result = service(server, "test-secret").summarizeReport(report);

            assertEquals("Sales were steady this week.", result.get("summary"));
            assertTrue(requestBody.get().contains("totalOrders"));
            assertTrue(requestBody.get().contains("Soup"));
            assertFalse(requestBody.get().contains("customerPhone"));
            assertFalse(requestBody.get().contains("03001234567"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void chatDraftRedactsContactDetailsAndUsesOnlyRecentMessages() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = newSuccessServer(requestBody, "We are sorry about the delay.");
        try {
            List<Map<String, Object>> messages = IntStream.range(0, 10)
                    .mapToObj(index -> Map.<String, Object>of(
                            "role", index % 2 == 0 ? "CUSTOMER" : "ADMIN",
                            "text", index == 0 ? "EARLY_MESSAGE"
                                    : index == 8 ? "Contact me at 03001234567 or guest@example.com"
                                    : "Message " + index,
                            "sender", "Private Customer", "orderId", 1000 + index))
                    .toList();

            Map<String, Object> result = service(server, "test-secret").draftChatReply(messages);

            assertEquals("We are sorry about the delay.", result.get("draft"));
            assertTrue(requestBody.get().contains("Message 9"));
            assertFalse(requestBody.get().contains("EARLY_MESSAGE"));
            assertFalse(requestBody.get().contains("03001234567"));
            assertFalse(requestBody.get().contains("guest@example.com"));
            assertFalse(requestBody.get().contains("Private Customer"));
            assertFalse(requestBody.get().contains("orderId"));
        } finally {
            server.stop(0);
        }
    }

    private static HttpServer newSuccessServer(
            AtomicReference<String> requestBody, String content) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8));
            byte[] response = Json.stringify(Map.of("choices", List.of(
                    Map.of("message", Map.of("content", content)))))
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        return server;
    }

    private static GroqAiService service(HttpServer server, String apiKey) {
        return service(server, apiKey, "test-model");
    }

    private static GroqAiService service(HttpServer server, String apiKey, String model) {
        return new GroqAiService(HttpClient.newHttpClient(),
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/chat"),
                apiKey, model);
    }

    private static List<Map<String, Object>> reviews() {
        return List.of(Map.of("type", "SERVICE", "rating", 4, "review", "Helpful staff"));
    }
}
