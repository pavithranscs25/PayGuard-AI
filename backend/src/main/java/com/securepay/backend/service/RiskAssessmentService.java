package com.securepay.backend.service;

import com.securepay.backend.fraud.RuleEngineReport;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Orchestrates pre-transaction risk assessment across feature extraction and rule evaluation.
 * Expanded in subsequent phases with ML scoring, aggregation, decisions, and AI explanations.
 */
@Service
public class RiskAssessmentService {

    private final FraudDetectionService fraudDetectionService;

    public RiskAssessmentService(FraudDetectionService fraudDetectionService) {
        this.fraudDetectionService = fraudDetectionService;
    }

    public RuleEngineReport assessRulesOnly(String userEmail,
                                            String receiver,
                                            BigDecimal amount,
                                            String paymentMethod,
                                            LocalDateTime referenceTime) {
        return fraudDetectionService.detect(userEmail, receiver, amount, paymentMethod, referenceTime);
    }
}
