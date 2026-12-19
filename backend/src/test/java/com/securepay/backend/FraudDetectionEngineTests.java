package com.securepay.backend;

import com.securepay.backend.config.FraudDetectionProperties;
import com.securepay.backend.entity.Transaction;
import com.securepay.backend.fraud.FraudSeverity;
import com.securepay.backend.fraud.RuleEngineReport;
import com.securepay.backend.fraud.RuleEvaluationResult;
import com.securepay.backend.fraud.TransactionFeatures;
import com.securepay.backend.repository.TransactionRepository;
import com.securepay.backend.service.FeatureExtractionService;
import com.securepay.backend.service.FraudDetectionService;
import com.securepay.backend.service.RuleEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class FraudDetectionEngineTests {

    private TransactionRepository transactionRepository;
    private FraudDetectionProperties properties;
    private FraudDetectionService fraudDetectionService;

    @BeforeEach
    void setUp() {
        transactionRepository = Mockito.mock(TransactionRepository.class);
        properties = new FraudDetectionProperties();
        FeatureExtractionService featureExtractionService = new FeatureExtractionService(transactionRepository, properties);
        RuleEngine ruleEngine = new RuleEngine(properties);
        fraudDetectionService = new FraudDetectionService(featureExtractionService, ruleEngine);
    }

    @Test
    void normalTransactionTriggersNoRules() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 19, 14, 0, 0);
        when(transactionRepository.findByUserEmailOrderByTimestampDescIdDesc("alice@example.com"))
                .thenReturn(List.of(
                        tx("TX1", "Bob", new BigDecimal("500.00"), "SUCCESS", now.minusDays(2)),
                        tx("TX2", "Bob", new BigDecimal("600.00"), "SUCCESS", now.minusDays(1))
                ));

        RuleEngineReport report = fraudDetectionService.detect(
                "alice@example.com", "Bob", new BigDecimal("550.00"), "UPI", now);

        assertEquals(6, report.getAllRules().size());
        assertTrue(report.getTriggeredRules().isEmpty());
        assertEquals(0.0, report.getRuleScore());
        assertEquals(FraudSeverity.NONE, report.getHighestSeverity());
        assertFalse(report.getFeatures().isNewBeneficiary());
    }

    @Test
    void highValueToNewBeneficiaryTriggersHighValueNewBeneficiaryAndBehaviourRules() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 19, 15, 0, 0);
        when(transactionRepository.findByUserEmailOrderByTimestampDescIdDesc("alice@example.com"))
                .thenReturn(List.of(
                        tx("TX1", "Bob", new BigDecimal("500.00"), "SUCCESS", now.minusDays(3)),
                        tx("TX2", "Charlie", new BigDecimal("700.00"), "SUCCESS", now.minusDays(1))
                ));

        RuleEngineReport report = fraudDetectionService.detect(
                "alice@example.com", "UnknownMerchant", new BigDecimal("80000.00"), "UPI", now);

        Set<String> triggeredIds = report.getTriggeredRules().stream()
                .map(RuleEvaluationResult::getRuleId)
                .collect(Collectors.toSet());

        assertTrue(triggeredIds.contains("RULE_A_HIGH_VALUE"));
        assertTrue(triggeredIds.contains("RULE_C_NEW_BENEFICIARY"));
        assertTrue(triggeredIds.contains("RULE_F_ABNORMAL_BEHAVIOUR"));
        assertTrue(report.getRuleScore() >= 70.0);
        assertEquals(FraudSeverity.CRITICAL, report.getHighestSeverity());
        assertTrue(report.getFeatures().isNewBeneficiary());
    }

    @Test
    void rapidRepeatedTransactionsAndUnusualFrequencyAreDetected() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 19, 12, 30, 0);
        List<Transaction> recent = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            recent.add(tx("TX" + i, "Merchant" + i, new BigDecimal("1000.00"), "SUCCESS", now.minusMinutes(i)));
        }
        when(transactionRepository.findByUserEmailOrderByTimestampDescIdDesc("alice@example.com"))
                .thenReturn(recent);

        RuleEngineReport report = fraudDetectionService.detect(
                "alice@example.com", "Merchant7", new BigDecimal("1000.00"), "UPI", now);

        Set<String> triggeredIds = report.getTriggeredRules().stream()
                .map(RuleEvaluationResult::getRuleId)
                .collect(Collectors.toSet());

        assertTrue(triggeredIds.contains("RULE_B_RAPID_REPEAT"));
        assertTrue(triggeredIds.contains("RULE_E_UNUSUAL_FREQUENCY"));
        assertTrue(triggeredIds.contains("RULE_F_ABNORMAL_BEHAVIOUR"));
        assertTrue(report.getFeatures().getRecentCount5Min() >= 4);
    }

    @Test
    void multipleFailedTransactionsAndLateNightUnusualHourTriggerRules() {
        LocalDateTime lateNight = LocalDateTime.of(2026, 12, 19, 2, 15, 0);
        when(transactionRepository.findByUserEmailOrderByTimestampDescIdDesc("alice@example.com"))
                .thenReturn(List.of(
                        tx("TX1", "Bob", new BigDecimal("4000.00"), "FAILED", lateNight.minusHours(2)),
                        tx("TX2", "Bob", new BigDecimal("4500.00"), "BLOCKED", lateNight.minusHours(1))
                ));

        RuleEngineReport report = fraudDetectionService.detect(
                "alice@example.com", "Bob", new BigDecimal("6000.00"), "UPI", lateNight);

        Set<String> triggeredIds = report.getTriggeredRules().stream()
                .map(RuleEvaluationResult::getRuleId)
                .collect(Collectors.toSet());

        assertTrue(triggeredIds.contains("RULE_D_MULTIPLE_FAILURES"));
        assertTrue(triggeredIds.contains("RULE_F_ABNORMAL_BEHAVIOUR"));
        assertTrue(report.getFeatures().isUnusualHour());
        assertEquals(2, report.getFeatures().getFailedTransactionCount24Hours());
    }

    @Test
    void configurableThresholdsAreRespected() {
        properties.setHighValueThreshold(new BigDecimal("1000.00"));
        LocalDateTime now = LocalDateTime.of(2026, 12, 19, 14, 0, 0);
        when(transactionRepository.findByUserEmailOrderByTimestampDescIdDesc("alice@example.com"))
                .thenReturn(List.of());

        RuleEngineReport report = fraudDetectionService.detect(
                "alice@example.com", "Bob", new BigDecimal("1500.00"), "UPI", now);

        TransactionFeatures features = report.getFeatures();
        assertTrue(features.isFirstTransaction());
        assertTrue(report.getTriggeredRules().stream()
                .anyMatch(r -> "RULE_A_HIGH_VALUE".equals(r.getRuleId())));
    }

    private Transaction tx(String id, String receiver, BigDecimal amount, String status, LocalDateTime ts) {
        Transaction t = new Transaction();
        t.setTransactionId(id);
        t.setUserEmail("alice@example.com");
        t.setSender("Alice");
        t.setReceiver(receiver);
        t.setAmount(amount);
        t.setStatus(status);
        t.setTimestamp(ts);
        t.setPaymentMethod("UPI");
        t.setIntegrityHash("a".repeat(64));
        return t;
    }
}
