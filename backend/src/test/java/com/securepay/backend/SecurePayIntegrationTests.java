package com.securepay.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.securepay.backend.entity.Transaction;
import com.securepay.backend.repository.TransactionRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurePayIntegrationTests {

    private static HttpServer mlMockServer;
    private static int mlMockPort;

    @BeforeAll
    static void startMlStubServer() throws Exception {
        mlMockServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mlMockServer.createContext("/health", exchange -> {
            byte[] body = "{\"status\":\"UP\",\"modelsLoaded\":true,\"modelVersion\":\"1.0\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        mlMockServer.createContext("/predict", exchange -> {
            byte[] body = ("{\"xgboostProbability\":0.05,\"predictedClass\":\"LEGITIMATE\","
                    + "\"anomalyScore\":0.10,\"isAnomaly\":false,\"modelVersion\":\"1.0\",\"isFallback\":false}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        mlMockServer.start();
        mlMockPort = mlMockServer.getAddress().getPort();
    }

    @AfterAll
    static void stopMlStubServer() {
        if (mlMockServer != null) {
            mlMockServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void configureMlProperties(DynamicPropertyRegistry registry) {
        registry.add("payguard.ml.base-url", () -> "http://127.0.0.1:" + mlMockPort);
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TransactionRepository transactionRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newHttpClient();

    private String baseUrl(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpResponse<String> postJson(String path, Object body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl(path)))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl(path)))
                .GET();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> putJson(String path, Object body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl(path)))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void fullPaymentAndIntegrityLifecycleWorks() throws Exception {
        // 1. Register user 1 & reject duplicate email
        HttpResponse<String> reg1 = postJson("/auth/register", Map.of(
                "name", "Alice",
                "email", "alice@example.com",
                "password", "secret123"
        ), null);
        assertEquals(201, reg1.statusCode());

        HttpResponse<String> regDup = postJson("/auth/register", Map.of(
                "name", "Alice Dup",
                "email", "alice@example.com",
                "password", "secret123"
        ), null);
        assertEquals(409, regDup.statusCode());

        // 2. Bad login fails with 401; valid login returns token + name
        HttpResponse<String> badLogin = postJson("/auth/login", Map.of(
                "email", "alice@example.com",
                "password", "wrongpass"
        ), null);
        assertEquals(401, badLogin.statusCode());

        HttpResponse<String> loginRes = postJson("/auth/login", Map.of(
                "email", "alice@example.com",
                "password", "secret123"
        ), null);
        assertEquals(200, loginRes.statusCode());
        JsonNode loginJson = objectMapper.readTree(loginRes.body());
        String token = loginJson.get("token").asText();
        assertNotNull(token);
        assertEquals("Alice", loginJson.get("name").asText());

        // 3. Profile & unauthenticated guard
        assertEquals(403, get("/auth/me", null).statusCode());
        HttpResponse<String> meRes = get("/auth/me", token);
        assertEquals(200, meRes.statusCode());
        assertEquals("Alice", objectMapper.readTree(meRes.body()).get("name").asText());

        // 4. Create payment
        HttpResponse<String> payRes = postJson("/payment", Map.of(
                "receiver", "Bob",
                "amount", 500,
                "remarks", "Lunch split",
                "paymentMethod", "UPI"
        ), token);
        assertEquals(201, payRes.statusCode());
        JsonNode payJson = objectMapper.readTree(payRes.body());
        String txId = payJson.get("transactionId").asText();
        assertTrue(txId.startsWith("TX"));
        assertEquals("Alice", payJson.get("sender").asText());
        assertEquals("Bob", payJson.get("receiver").asText());
        assertEquals("SUCCESS", payJson.get("status").asText());
        assertEquals(64, payJson.get("integrityHash").asText().length());

        // 5. History & Single Transaction
        HttpResponse<String> historyRes = get("/payment/history", token);
        assertEquals(200, historyRes.statusCode());
        JsonNode historyArr = objectMapper.readTree(historyRes.body());
        assertEquals(1, historyArr.size());
        assertEquals(txId, historyArr.get(0).get("transactionId").asText());

        HttpResponse<String> detailRes = get("/payment/" + txId, token);
        assertEquals(200, detailRes.statusCode());
        assertEquals(404, get("/payment/TX0000000000", token).statusCode());

        // 6. Another user cannot access Alice's transaction (403)
        postJson("/auth/register", Map.of(
                "name", "Mallory",
                "email", "mallory@example.com",
                "password", "secret123"
        ), null);
        String malloryToken = objectMapper.readTree(postJson("/auth/login", Map.of(
                "email", "mallory@example.com",
                "password", "secret123"
        ), null).body()).get("token").asText();
        assertEquals(403, get("/payment/" + txId, malloryToken).statusCode());

        // 7. Verify untouched transaction -> NO TAMPER
        HttpResponse<String> verifyOk = get("/integrity/verify/" + txId, token);
        assertEquals(200, verifyOk.statusCode());
        assertEquals("NO TAMPER", verifyOk.body());

        // 8. Simulate direct DB tampering and verify -> TAMPER DETECTED
        Transaction txEntity = transactionRepository.findByTransactionId(txId).orElseThrow();
        txEntity.setAmount(new BigDecimal("9999.00"));
        transactionRepository.saveAndFlush(txEntity);

        HttpResponse<String> verifyTampered = get("/integrity/verify/" + txId, token);
        assertEquals(200, verifyTampered.statusCode());
        assertEquals("TAMPER DETECTED", verifyTampered.body());

        // 9. Audit log contains both NO TAMPER and TAMPER DETECTED with changedFields
        HttpResponse<String> auditRes = get("/integrity/audit/" + txId, token);
        assertEquals(200, auditRes.statusCode());
        JsonNode audits = objectMapper.readTree(auditRes.body());
        assertEquals(2, audits.size());
        assertEquals("TAMPER DETECTED", audits.get(0).get("result").asText());
        assertTrue(audits.get(0).get("changedFields").asText().contains("amount: 500.00 -> 9999.00"));
        assertEquals("NO TAMPER", audits.get(1).get("result").asText());
        assertEquals("None", audits.get(1).get("changedFields").asText());

        // 10. Change password works
        HttpResponse<String> pwdRes = putJson("/auth/change-password", Map.of(
                "currentPassword", "secret123",
                "newPassword", "newpass456"
        ), token);
        assertEquals(200, pwdRes.statusCode());
        assertEquals(200, postJson("/auth/login", Map.of(
                "email", "alice@example.com",
                "password", "newpass456"
        ), null).statusCode());
    }
}
