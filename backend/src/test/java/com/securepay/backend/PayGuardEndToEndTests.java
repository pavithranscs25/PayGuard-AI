package com.securepay.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.securepay.backend.entity.Transaction;
import com.securepay.backend.repository.FraudAlertRepository;
import com.securepay.backend.repository.FraudAssessmentRepository;
import com.securepay.backend.repository.IntegritySnapshotRepository;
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
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PayGuardEndToEndTests {

    private static HttpServer mlServer;
    private static int mlPort;
    private static final AtomicBoolean mlOnline = new AtomicBoolean(true);
    private static final ObjectMapper STATIC_MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private IntegritySnapshotRepository snapshotRepository;

    @Autowired
    private FraudAssessmentRepository assessmentRepository;

    @Autowired
    private FraudAlertRepository alertRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeAll
    static void startAdaptiveMlServer() throws Exception {
        mlServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mlServer.createContext("/health", exchange -> {
            if (!mlOnline.get()) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            }
            byte[] body = ("{\"status\":\"UP\",\"modelsLoaded\":true,\"xgboostLoaded\":true,"
                    + "\"isolationForestLoaded\":true,\"isFallback\":false,\"modelVersion\":\"1.0-e2e\"}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        mlServer.createContext("/predict", exchange -> {
            if (!mlOnline.get()) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            }
            String reqStr = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            JsonNode req = STATIC_MAPPER.readTree(reqStr);
            double amount = req.path("amount").asDouble(0.0);
            int recent5m = req.path("recentCount5Min").asInt(0);
            boolean newBene = req.path("newBeneficiary").asBoolean(false);

            double xgb = 0.06;
            double iso = 0.09;
            String cls = "LEGITIMATE";
            boolean anomaly = false;

            if ((amount >= 75000.0 && newBene) || recent5m >= 3) {
                xgb = 0.89;
                iso = 0.84;
                cls = "FRAUD";
                anomaly = true;
            } else if (amount >= 25000.0 && newBene) {
                xgb = 0.56;
                iso = 0.49;
                cls = "FRAUD";
                anomaly = false;
            }

            String json = String.format(
                    "{\"xgboostProbability\":%.4f,\"predictedClass\":\"%s\",\"anomalyScore\":%.4f,"
                            + "\"isAnomaly\":%s,\"modelVersion\":\"1.0-e2e\",\"modelStatus\":\"TRAINED\",\"isFallback\":false}",
                    xgb, cls, iso, anomaly
            );
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        mlServer.start();
        mlPort = mlServer.getAddress().getPort();
    }

    @AfterAll
    static void stopMlServer() {
        if (mlServer != null) {
            mlServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("payguard.ml.base-url", () -> "http://127.0.0.1:" + mlPort);
    }

    private String baseUrl(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpResponse<String> post(String path, Object body, String token, Map<String, String> extraHeaders) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl(path)))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (extraHeaders != null) {
            extraHeaders.forEach(builder::header);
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

    private HttpResponse<String> put(String path, Object body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl(path)))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String registerAndLogin(String name, String email) throws Exception {
        HttpResponse<String> reg = post("/auth/register", Map.of(
                "name", name,
                "email", email,
                "password", "password123"
        ), null, null);
        assertEquals(201, reg.statusCode());

        HttpResponse<String> login = post("/auth/login", Map.of(
                "email", email,
                "password", "password123"
        ), null, null);
        assertEquals(200, login.statusCode());
        return objectMapper.readTree(login.body()).get("token").asText();
    }

    @Test
    void test1_4_6_7_8_normalPaymentIntegrityAuthAndIdempotency() throws Exception {
        mlOnline.set(true);

        // TEST 7: Protected endpoints require JWT
        assertEquals(403, get("/api/dashboard/summary", null).statusCode());
        assertEquals(403, get("/api/alerts", null).statusCode());
        assertEquals(403, get("/payment/history", null).statusCode());

        String token = registerAndLogin("Bob Test", "bob.e2e@example.com");

        // TEST 1 & TEST 6: Normal transaction via /payment/send with Gemini fallback explanation
        HttpResponse<String> normalRes = post("/payment/send", Map.of(
                "receiver", "CoffeeShop",
                "amount", 450.00,
                "remarks", "Morning coffee",
                "paymentMethod", "UPI"
        ), token, Map.of("Idempotency-Key", "idem-normal-001"));
        assertEquals(201, normalRes.statusCode());

        JsonNode normalJson = objectMapper.readTree(normalRes.body());
        String txId = normalJson.get("transactionId").asText();
        assertEquals("ALLOW", normalJson.get("decision").asText());
        assertEquals("SUCCESS", normalJson.get("status").asText());
        assertEquals("COMPLETE", normalJson.get("assessmentStatus").asText());
        assertTrue(normalJson.get("riskScore").asDouble() <= 30.0);
        assertEquals(64, normalJson.get("integrityHash").asText().length());
        assertEquals("VALID", normalJson.get("integrityStatus").asText());
        assertFalse(normalJson.get("explanationFromAi").asBoolean());
        assertFalse(normalJson.get("aiExplanation").asText().isBlank());
        assertTrue(snapshotRepository.findByTransactionId(txId).isPresent());
        assertTrue(assessmentRepository.findByTransactionId(txId).isPresent());

        // TEST 8: Duplicate transaction with same Idempotency-Key must not create second record
        long countBefore = transactionRepository.findByUserEmailOrderByTimestampDescIdDesc("bob.e2e@example.com").size();
        HttpResponse<String> dupRes = post("/payment/send", Map.of(
                "receiver", "CoffeeShop",
                "amount", 450.00,
                "remarks", "Morning coffee",
                "paymentMethod", "UPI"
        ), token, Map.of("Idempotency-Key", "idem-normal-001"));
        assertEquals(200, dupRes.statusCode());
        JsonNode dupJson = objectMapper.readTree(dupRes.body());
        assertEquals(txId, dupJson.get("transactionId").asText());
        assertTrue(dupJson.get("idempotentReplay").asBoolean());
        long countAfter = transactionRepository.findByUserEmailOrderByTimestampDescIdDesc("bob.e2e@example.com").size();
        assertEquals(countBefore, countAfter);

        // TEST 4: Direct DB tampering triggers TAMPERED / TAMPER DETECTED
        assertEquals("NO TAMPER", get("/integrity/verify/" + txId, token).body());

        Transaction tx = transactionRepository.findByTransactionId(txId).orElseThrow();
        tx.setAmount(new BigDecimal("99999.00"));
        transactionRepository.saveAndFlush(tx);

        assertEquals("TAMPER DETECTED", get("/integrity/verify/" + txId, token).body());

        HttpResponse<String> lifecycleRes = get("/api/transactions/" + txId, token);
        assertEquals(200, lifecycleRes.statusCode());
        JsonNode lifecycle = objectMapper.readTree(lifecycleRes.body());
        assertEquals("TAMPERED", lifecycle.get("integrity").get("integrityStatus").asText());
        assertTrue(lifecycle.get("integrity").get("changedFields").asText().contains("amount: 450.00 -> 99999.00"));

        JsonNode summary = objectMapper.readTree(get("/api/dashboard/summary", token).body());
        assertEquals(1, summary.get("tamperedTransactionRecords").asLong());
    }

    @Test
    void test2_highValueNewBeneficiaryVerifyAndHoldLifecycle() throws Exception {
        mlOnline.set(true);
        String token = registerAndLogin("Carol Risk", "carol.e2e@example.com");

        // Build normal low-value baseline first
        assertEquals(201, post("/payment/send", Map.of(
                "receiver", "RegularStore",
                "amount", 500.00,
                "paymentMethod", "UPI"
        ), token, null).statusCode());

        // Moderate high-value to new beneficiary -> VERIFY / PENDING (cannot complete without confirmation)
        HttpResponse<String> verifyRes = post("/payment/send", Map.of(
                "receiver", "NewElectronics",
                "amount", 30000.00,
                "paymentMethod", "UPI"
        ), token, null);
        assertEquals(201, verifyRes.statusCode());
        JsonNode verifyJson = objectMapper.readTree(verifyRes.body());
        String pendingTxId = verifyJson.get("transactionId").asText();
        assertEquals("VERIFY", verifyJson.get("decision").asText());
        assertEquals("PENDING", verifyJson.get("status").asText());
        assertTrue(verifyJson.get("integrityHash").isNull());
        assertTrue(snapshotRepository.findByTransactionId(pendingTxId).isEmpty());

        // Confirm pending verification -> transitions to SUCCESS + generates SHA-256 snapshot
        HttpResponse<String> confirmRes = post("/payment/" + pendingTxId + "/confirm", Map.of(
                "approve", true,
                "note", "Verified via step-up check"
        ), token, null);
        assertEquals(200, confirmRes.statusCode());
        JsonNode confirmed = objectMapper.readTree(confirmRes.body());
        assertEquals("SUCCESS", confirmed.get("status").asText());
        assertEquals(64, confirmed.get("integrityHash").asText().length());
        assertTrue(snapshotRepository.findByTransactionId(pendingTxId).isPresent());
        assertEquals("NO TAMPER", get("/integrity/verify/" + pendingTxId, token).body());

        // Extreme high-value to new beneficiary -> HOLD/BLOCK + Fraud Alert + no IntegritySnapshot
        HttpResponse<String> holdRes = post("/payment/send", Map.of(
                "receiver", "BrandNewMule",
                "amount", 90000.00,
                "paymentMethod", "UPI"
        ), token, null);
        assertEquals(201, holdRes.statusCode());
        JsonNode holdJson = objectMapper.readTree(holdRes.body());
        String heldTxId = holdJson.get("transactionId").asText();
        assertTrue("HOLD".equals(holdJson.get("decision").asText()) || "BLOCK".equals(holdJson.get("decision").asText()));
        assertTrue("HELD".equals(holdJson.get("status").asText()) || "BLOCKED".equals(holdJson.get("status").asText()));
        assertTrue(holdJson.get("alertCreated").asBoolean());
        assertTrue(snapshotRepository.findByTransactionId(heldTxId).isEmpty());

        // Cannot self-confirm HELD/BLOCKED transaction
        assertEquals(409, post("/payment/" + heldTxId + "/confirm", Map.of("approve", true), token, null).statusCode());

        // Fraud alert visible in /api/alerts and reviewable
        JsonNode alerts = objectMapper.readTree(get("/api/alerts", token).body());
        assertTrue(alerts.size() >= 1);
        long alertId = alerts.get(0).get("id").asLong();
        HttpResponse<String> reviewRes = put("/api/alerts/" + alertId + "/review", Map.of("reviewStatus", "CONFIRMED_FRAUD"), token);
        assertEquals(200, reviewRes.statusCode());
        assertEquals("CONFIRMED_FRAUD", objectMapper.readTree(reviewRes.body()).get("reviewStatus").asText());
    }

    @Test
    void test3_rapidRepeatedTransactionsTriggerVelocityAndAlert() throws Exception {
        mlOnline.set(true);
        String token = registerAndLogin("Dave Velocity", "dave.e2e@example.com");

        for (int i = 1; i <= 3; i++) {
            assertEquals(201, post("/payment/send", Map.of(
                    "receiver", "FastRecipient" + i,
                    "amount", 12000.00,
                    "paymentMethod", "UPI"
            ), token, null).statusCode());
        }

        // 4th rapid transfer triggers rapid repeat rule + ML fraud -> HOLD/BLOCK + alert
        HttpResponse<String> burstRes = post("/payment/send", Map.of(
                "receiver", "FastRecipient4",
                "amount", 35000.00,
                "paymentMethod", "UPI"
        ), token, null);
        assertEquals(201, burstRes.statusCode());
        JsonNode burstJson = objectMapper.readTree(burstRes.body());
        assertTrue(burstJson.get("riskScore").asDouble() > 70.0);
        assertTrue("HOLD".equals(burstJson.get("decision").asText()) || "BLOCK".equals(burstJson.get("decision").asText()));
        assertTrue(burstJson.get("alertCreated").asBoolean());
        assertFalse(alertRepository.findByTransactionIdOrderByCreatedAtDescIdDesc(
                burstJson.get("transactionId").asText()).isEmpty());
    }

    @Test
    void test5_mlUnavailableMarksIncompleteAndPreventsSilentLowRiskAllow() throws Exception {
        String token = registerAndLogin("Eve Fallback", "eve.e2e@example.com");

        mlOnline.set(false);
        try {
            // Even a dry-run analyze detects ML outage
            HttpResponse<String> analyzeRes = post("/api/transactions/analyze", Map.of(
                    "receiver", "KnownCafe",
                    "amount", 300.00,
                    "paymentMethod", "UPI"
            ), token, null);
            assertEquals(200, analyzeRes.statusCode());
            JsonNode analyzeJson = objectMapper.readTree(analyzeRes.body());
            assertFalse(analyzeJson.get("mlPrediction").get("available").asBoolean());
            assertEquals("INCOMPLETE", analyzeJson.get("aggregatedRisk").get("assessmentStatus").asText());
            assertNotEquals("ALLOW", analyzeJson.get("decisionOutcome").get("decision").asText());

            // Actual payment must NOT silently ALLOW
            HttpResponse<String> payRes = post("/payment/send", Map.of(
                    "receiver", "KnownCafe",
                    "amount", 300.00,
                    "paymentMethod", "UPI"
            ), token, null);
            assertEquals(201, payRes.statusCode());
            JsonNode payJson = objectMapper.readTree(payRes.body());
            assertEquals("INCOMPLETE", payJson.get("assessmentStatus").asText());
            assertEquals("VERIFY", payJson.get("decision").asText());
            assertEquals("PENDING", payJson.get("status").asText());
            assertTrue(payJson.get("riskScore").asDouble() >= 35.0);
            assertTrue(snapshotRepository.findByTransactionId(payJson.get("transactionId").asText()).isEmpty());

            HttpResponse<String> healthRes = get("/api/fraud/health", token);
            assertEquals(200, healthRes.statusCode());
            assertFalse(objectMapper.readTree(healthRes.body()).get("mlService").get("reachable").asBoolean());
        } finally {
            mlOnline.set(true);
        }
    }
}
