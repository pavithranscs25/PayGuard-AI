package com.securepay.backend.service;

import com.securepay.backend.fraud.RuleEngineReport;
import com.securepay.backend.fraud.TransactionFeatures;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Coordinates feature extraction and deterministic rule engine evaluation.
 */
@Service
public class FraudDetectionService {

    private final FeatureExtractionService featureExtractionService;
    private final RuleEngine ruleEngine;

    public FraudDetectionService(FeatureExtractionService featureExtractionService,
                                 RuleEngine ruleEngine) {
        this.featureExtractionService = featureExtractionService;
        this.ruleEngine = ruleEngine;
    }

    public RuleEngineReport detect(String userEmail,
                                   String receiver,
                                   BigDecimal amount,
                                   String paymentMethod,
                                   LocalDateTime referenceTime) {
        return detect(userEmail, receiver, amount, paymentMethod, referenceTime, null);
    }

    public RuleEngineReport detect(String userEmail,
                                   String receiver,
                                   BigDecimal amount,
                                   String paymentMethod,
                                   LocalDateTime referenceTime,
                                   String excludeTransactionId) {
        TransactionFeatures features = featureExtractionService.extractFeatures(
                userEmail, receiver, amount, paymentMethod, referenceTime, excludeTransactionId);
        return ruleEngine.evaluate(features);
    }
}
