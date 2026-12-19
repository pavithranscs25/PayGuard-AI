package com.securepay.backend;

import com.securepay.backend.fraud.AggregatedRiskResult;
import com.securepay.backend.fraud.AssessmentStatus;
import com.securepay.backend.fraud.DecisionOutcome;
import com.securepay.backend.fraud.FraudSeverity;
import com.securepay.backend.fraud.MlPredictionResult;
import com.securepay.backend.fraud.RiskAssessmentResult;
import com.securepay.backend.fraud.RuleEngineReport;
import com.securepay.backend.fraud.RuleEvaluationResult;
import com.securepay.backend.fraud.TransactionDecision;
import com.securepay.backend.fraud.TransactionFeatures;
import com.securepay.backend.service.AIExplanationService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class AIExplanationServiceTests {

    @Test
    @SuppressWarnings("unchecked")
    void fallbackExplanationWorksWhenGeminiUnavailableAndContainsNoPii() {
        ObjectProvider<ChatClient.Builder> emptyProvider = Mockito.mock(ObjectProvider.class);
        when(emptyProvider.getIfAvailable()).thenReturn(null);

        AIExplanationService service = new AIExplanationService(emptyProvider, "not-configured", true);

        RiskAssessmentResult assessment = sampleAssessment();
        String sanitized = service.buildMinimizedPromptPayload(assessment);
        assertFalse(sanitized.contains("alice@example.com"));
        assertFalse(sanitized.contains("UnknownMule"));
        assertFalse(sanitized.contains("Bearer"));

        AIExplanationService.ExplanationOutput output = service.generateExplanation(assessment);
        assertFalse(output.isGeneratedByAi());
        assertEquals("STRUCTURED_FALLBACK", output.getProvider());
        assertTrue(output.getExplanation().contains("HOLD"));
        assertTrue(output.getExplanation().contains("XGBoost"));
        assertTrue(output.getExplanation().contains("Isolation Forest"));
        assertTrue(output.getExplanation().contains("High-Value Transaction"));
        // Decision must remain untouched
        assertEquals(TransactionDecision.HOLD, assessment.getDecisionOutcome().getDecision());
        assertEquals(80.10, assessment.getAggregatedRisk().getFinalRiskScore());
    }

    @Test
    @SuppressWarnings("unchecked")
    void geminiFailureFallsBackGracefullyWithoutAlteringDecision() {
        ObjectProvider<ChatClient.Builder> failingProvider = Mockito.mock(ObjectProvider.class);
        ChatClient.Builder builder = Mockito.mock(ChatClient.Builder.class);
        when(failingProvider.getIfAvailable()).thenReturn(builder);
        when(builder.defaultSystem(Mockito.anyString())).thenThrow(new RuntimeException("Gemini API quota exceeded"));

        AIExplanationService service = new AIExplanationService(failingProvider, "real-looking-key", true);
        RiskAssessmentResult assessment = sampleAssessment();

        AIExplanationService.ExplanationOutput output = service.generateExplanation(assessment);
        assertFalse(output.isGeneratedByAi());
        assertEquals("STRUCTURED_FALLBACK", output.getProvider());
        assertEquals(TransactionDecision.HOLD, assessment.getDecisionOutcome().getDecision());
    }

    private RiskAssessmentResult sampleAssessment() {
        TransactionFeatures features = TransactionFeatures.builder()
                .amount(new BigDecimal("85000.00"))
                .paymentMethod("UPI")
                .newBeneficiary(true)
                .transactionHour(2)
                .unusualHour(true)
                .recentCount5Min(3)
                .recentCount1Hour(4)
                .recentCount24Hours(5)
                .failedTransactionCount24Hours(1)
                .build();

        RuleEvaluationResult rule = RuleEvaluationResult.builder()
                .ruleId("RULE_A_HIGH_VALUE")
                .ruleName("High-Value Transaction")
                .description("Amount exceeds high-value threshold")
                .triggered(true)
                .severity(FraudSeverity.HIGH)
                .scoreContribution(35.0)
                .build();

        RuleEngineReport rules = RuleEngineReport.builder()
                .features(features)
                .allRules(List.of(rule))
                .triggeredRules(List.of(rule))
                .ruleScore(75.0)
                .highestSeverity(FraudSeverity.HIGH)
                .build();

        MlPredictionResult ml = MlPredictionResult.builder()
                .available(true)
                .xgboostProbability(0.88)
                .predictedClass("FRAUD")
                .anomalyScore(0.77)
                .anomaly(true)
                .modelVersion("1.0")
                .modelStatus("TRAINED")
                .build();

        AggregatedRiskResult agg = AggregatedRiskResult.builder()
                .ruleScore(75.0)
                .xgboostProbability(0.88)
                .anomalyScore(0.77)
                .finalRiskScore(80.10)
                .assessmentStatus(AssessmentStatus.COMPLETE)
                .mlAvailable(true)
                .modelVersion("1.0")
                .build();

        DecisionOutcome decision = DecisionOutcome.builder()
                .decision(TransactionDecision.HOLD)
                .transactionStatus("HELD")
                .paymentPermitted(false)
                .alertRequired(true)
                .alertSeverity(FraudSeverity.HIGH)
                .decisionReason("High risk score exceeds threshold")
                .build();

        return RiskAssessmentResult.builder()
                .ruleReport(rules)
                .mlPrediction(ml)
                .aggregatedRisk(agg)
                .decisionOutcome(decision)
                .build();
    }
}
