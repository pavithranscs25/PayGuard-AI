package com.securepay.backend.service;

import com.securepay.backend.fraud.AggregatedRiskResult;
import com.securepay.backend.fraud.DecisionOutcome;
import com.securepay.backend.fraud.MlPredictionResult;
import com.securepay.backend.fraud.RiskAssessmentResult;
import com.securepay.backend.fraud.RuleEngineReport;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Orchestrates full pre-transaction fraud assessment: feature extraction, rule evaluation,
 * ML inference, risk aggregation, and deterministic transaction decisioning.
 */
@Service
public class RiskAssessmentService {

    private final FraudDetectionService fraudDetectionService;
    private final PayGuardMlClient mlClient;
    private final RiskAggregator riskAggregator;
    private final TransactionDecisionService decisionService;
    private final AIExplanationService aiExplanationService;

    public RiskAssessmentService(FraudDetectionService fraudDetectionService,
                                 PayGuardMlClient mlClient,
                                 RiskAggregator riskAggregator,
                                 TransactionDecisionService decisionService,
                                 AIExplanationService aiExplanationService) {
        this.fraudDetectionService = fraudDetectionService;
        this.mlClient = mlClient;
        this.riskAggregator = riskAggregator;
        this.decisionService = decisionService;
        this.aiExplanationService = aiExplanationService;
    }

    public RuleEngineReport assessRulesOnly(String userEmail,
                                            String receiver,
                                            BigDecimal amount,
                                            String paymentMethod,
                                            LocalDateTime referenceTime) {
        return fraudDetectionService.detect(userEmail, receiver, amount, paymentMethod, referenceTime);
    }

    public RiskAssessmentResult assessTransaction(String userEmail,
                                                  String receiver,
                                                  BigDecimal amount,
                                                  String paymentMethod,
                                                  LocalDateTime referenceTime) {
        return assessTransaction(userEmail, receiver, amount, paymentMethod, referenceTime, null);
    }

    public RiskAssessmentResult assessTransaction(String userEmail,
                                                  String receiver,
                                                  BigDecimal amount,
                                                  String paymentMethod,
                                                  LocalDateTime referenceTime,
                                                  String excludeTransactionId) {
        RuleEngineReport ruleReport = fraudDetectionService.detect(
                userEmail, receiver, amount, paymentMethod, referenceTime, excludeTransactionId);
        MlPredictionResult mlPrediction = mlClient.predict(ruleReport.getFeatures());
        AggregatedRiskResult aggregatedRisk = riskAggregator.aggregate(ruleReport, mlPrediction);
        DecisionOutcome decisionOutcome = decisionService.decide(aggregatedRisk, ruleReport);

        RiskAssessmentResult interim = RiskAssessmentResult.builder()
                .ruleReport(ruleReport)
                .mlPrediction(mlPrediction)
                .aggregatedRisk(aggregatedRisk)
                .decisionOutcome(decisionOutcome)
                .build();

        AIExplanationService.ExplanationOutput explanation = aiExplanationService.generateExplanation(interim);
        interim.setAiExplanation(explanation.getExplanation());
        interim.setExplanationFromAi(explanation.isGeneratedByAi());
        return interim;
    }
}
