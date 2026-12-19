package com.securepay.backend;

import com.securepay.backend.config.PayGuardMlProperties;
import com.securepay.backend.config.PayGuardRiskProperties;
import com.securepay.backend.fraud.AggregatedRiskResult;
import com.securepay.backend.fraud.AssessmentStatus;
import com.securepay.backend.fraud.DecisionOutcome;
import com.securepay.backend.fraud.FraudSeverity;
import com.securepay.backend.fraud.MlHealthStatus;
import com.securepay.backend.fraud.MlPredictionResult;
import com.securepay.backend.fraud.RuleEngineReport;
import com.securepay.backend.fraud.TransactionDecision;
import com.securepay.backend.fraud.TransactionFeatures;
import com.securepay.backend.service.PayGuardMlClient;
import com.securepay.backend.service.RiskAggregator;
import com.securepay.backend.service.TransactionDecisionService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RiskAggregationAndDecisionTests {

    private PayGuardRiskProperties riskProperties;
    private RiskAggregator riskAggregator;
    private TransactionDecisionService decisionService;

    @BeforeEach
    void setUp() {
        riskProperties = new PayGuardRiskProperties();
        riskAggregator = new RiskAggregator(riskProperties);
        decisionService = new TransactionDecisionService(riskProperties);
    }

    @Test
    void lowRiskScoreAllowsTransactionDeterministically() {
        RuleEngineReport rules = reportWith(0.0, FraudSeverity.NONE);
        MlPredictionResult ml = MlPredictionResult.builder()
                .available(true)
                .xgboostProbability(0.08)
                .predictedClass("LEGITIMATE")
                .anomalyScore(0.12)
                .anomaly(false)
                .modelVersion("1.0")
                .fallback(false)
                .build();

        AggregatedRiskResult first = riskAggregator.aggregate(rules, ml);
        AggregatedRiskResult second = riskAggregator.aggregate(rules, ml);

        assertEquals(first.getFinalRiskScore(), second.getFinalRiskScore());
        assertEquals(5.80, first.getFinalRiskScore());
        assertEquals(AssessmentStatus.COMPLETE, first.getAssessmentStatus());

        DecisionOutcome decision = decisionService.decide(first, rules);
        assertEquals(TransactionDecision.ALLOW, decision.getDecision());
        assertEquals("SUCCESS", decision.getTransactionStatus());
        assertTrue(decision.isPaymentPermitted());
        assertFalse(decision.isAlertRequired());
    }

    @Test
    void mediumRiskScoreTriggersVerifyPending() {
        RuleEngineReport rules = reportWith(53.0, FraudSeverity.HIGH);
        MlPredictionResult ml = MlPredictionResult.builder()
                .available(true)
                .xgboostProbability(0.58)
                .predictedClass("FRAUD")
                .anomalyScore(0.44)
                .anomaly(false)
                .modelVersion("1.0")
                .build();

        AggregatedRiskResult risk = riskAggregator.aggregate(rules, ml);
        assertEquals(52.50, risk.getFinalRiskScore());

        DecisionOutcome decision = decisionService.decide(risk, rules);
        assertEquals(TransactionDecision.VERIFY, decision.getDecision());
        assertEquals("PENDING", decision.getTransactionStatus());
        assertFalse(decision.isPaymentPermitted());
        assertTrue(decision.isVerificationRequired());
        assertFalse(decision.isAlertRequired());
    }

    @Test
    void highAndCriticalRiskScoresTriggerHoldAndBlockWithAlerts() {
        RuleEngineReport rules = reportWith(78.0, FraudSeverity.HIGH);
        MlPredictionResult holdMl = MlPredictionResult.builder()
                .available(true)
                .xgboostProbability(0.84)
                .predictedClass("FRAUD")
                .anomalyScore(0.76)
                .anomaly(true)
                .modelVersion("1.0")
                .build();

        AggregatedRiskResult holdRisk = riskAggregator.aggregate(rules, holdMl);
        assertEquals(79.60, holdRisk.getFinalRiskScore());
        DecisionOutcome holdOutcome = decisionService.decide(holdRisk, rules);
        assertEquals(TransactionDecision.HOLD, holdOutcome.getDecision());
        assertEquals("HELD", holdOutcome.getTransactionStatus());
        assertFalse(holdOutcome.isPaymentPermitted());
        assertTrue(holdOutcome.isAlertRequired());

        RuleEngineReport criticalRules = reportWith(95.0, FraudSeverity.CRITICAL);
        MlPredictionResult blockMl = MlPredictionResult.builder()
                .available(true)
                .xgboostProbability(0.95)
                .predictedClass("FRAUD")
                .anomalyScore(0.92)
                .anomaly(true)
                .modelVersion("1.0")
                .build();

        AggregatedRiskResult blockRisk = riskAggregator.aggregate(criticalRules, blockMl);
        assertTrue(blockRisk.getFinalRiskScore() > 85.0);
        DecisionOutcome blockOutcome = decisionService.decide(blockRisk, criticalRules);
        assertEquals(TransactionDecision.BLOCK, blockOutcome.getDecision());
        assertEquals("BLOCKED", blockOutcome.getTransactionStatus());
        assertTrue(blockOutcome.isAlertRequired());
    }

    @Test
    void mlUnavailableAppliesSafeFallbackAndMarksAssessmentIncomplete() {
        RuleEngineReport zeroRuleReport = reportWith(0.0, FraudSeverity.NONE);
        MlPredictionResult unavailable = MlPredictionResult.unavailable("Connection refused");

        AggregatedRiskResult risk = riskAggregator.aggregate(zeroRuleReport, unavailable);
        assertEquals(AssessmentStatus.INCOMPLETE, risk.getAssessmentStatus());
        assertFalse(risk.isMlAvailable());
        assertNull(risk.getXgboostProbability());
        assertNull(risk.getAnomalyScore());
        assertTrue(risk.getFinalRiskScore() >= 35.0, "Missing ML prediction must not produce zero risk");

        DecisionOutcome decision = decisionService.decide(risk, zeroRuleReport);
        assertNotEquals(TransactionDecision.ALLOW, decision.getDecision());
        assertEquals(TransactionDecision.VERIFY, decision.getDecision());
        assertFalse(decision.isPaymentPermitted());
    }

    @Test
    void mlClientCommunicatesWithRestEndpointAndHandlesDowntime() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/health", exchange -> {
            byte[] body = "{\"status\":\"UP\",\"modelsLoaded\":true,\"modelVersion\":\"1.0\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.createContext("/predict", exchange -> {
            byte[] body = ("{\"xgboostProbability\":0.91,\"predictedClass\":\"FRAUD\","
                    + "\"anomalyScore\":0.88,\"isAnomaly\":true,\"modelVersion\":\"1.0\",\"isFallback\":false}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        int port = server.getAddress().getPort();

        try {
            PayGuardMlProperties mlProps = new PayGuardMlProperties();
            mlProps.setBaseUrl("http://127.0.0.1:" + port);
            PayGuardMlClient client = new PayGuardMlClient(mlProps);

            MlHealthStatus health = client.checkHealth();
            assertTrue(health.isReachable());
            assertTrue(health.isModelsLoaded());

            TransactionFeatures features = TransactionFeatures.builder()
                    .amount(new BigDecimal("50000.00"))
                    .recentAmount5Min(BigDecimal.ZERO)
                    .recentAmount1Hour(BigDecimal.ZERO)
                    .recentAmount24Hours(BigDecimal.ZERO)
                    .historicalAverageAmount(BigDecimal.ZERO)
                    .historicalMaxAmount(BigDecimal.ZERO)
                    .paymentMethod("UPI")
                    .build();

            MlPredictionResult pred = client.predict(features);
            assertTrue(pred.isAvailable());
            assertEquals(0.91, pred.getXgboostProbability());
            assertEquals(0.88, pred.getAnomalyScore());
            assertEquals("FRAUD", pred.getPredictedClass());
        } finally {
            server.stop(0);
        }

        // After server stops, client detects unavailability cleanly
        PayGuardMlProperties downProps = new PayGuardMlProperties();
        downProps.setBaseUrl("http://127.0.0.1:" + port);
        downProps.setConnectTimeoutMs(500);
        downProps.setReadTimeoutMs(500);
        PayGuardMlClient downClient = new PayGuardMlClient(downProps);

        MlPredictionResult downPred = downClient.predict(TransactionFeatures.builder()
                .amount(new BigDecimal("500.00"))
                .build());
        assertFalse(downPred.isAvailable());
        assertFalse(downClient.checkHealth().isReachable());
    }

    private RuleEngineReport reportWith(double score, FraudSeverity severity) {
        return RuleEngineReport.builder()
                .ruleScore(score)
                .highestSeverity(severity)
                .allRules(List.of())
                .triggeredRules(List.of())
                .build();
    }
}
