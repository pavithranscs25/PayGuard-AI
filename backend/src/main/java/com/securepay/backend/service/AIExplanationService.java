package com.securepay.backend.service;

import com.securepay.backend.fraud.AggregatedRiskResult;
import com.securepay.backend.fraud.DecisionOutcome;
import com.securepay.backend.fraud.MlPredictionResult;
import com.securepay.backend.fraud.RiskAssessmentResult;
import com.securepay.backend.fraud.RuleEngineReport;
import com.securepay.backend.fraud.RuleEvaluationResult;
import com.securepay.backend.fraud.TransactionFeatures;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Generates human-readable explanations for fraud assessments via Spring AI (Gemini)
 * with a deterministic structured fallback when Gemini is unavailable or unconfigured.
 *
 * SECURITY INVARIANT: This service is strictly an explanation engine. It receives only
 * minimized, non-identifying risk signals and never modifies scores, decisions, or records.
 */
@Service
public class AIExplanationService {

    private static final Logger log = LoggerFactory.getLogger(AIExplanationService.class);

    private static final String SYSTEM_PROMPT = """
            You are a financial cybersecurity analyst assistant for SentinelPay - PayGuard AI.
            Explain clearly and concisely (3-5 sentences) why a transaction received its backend fraud risk score and decision.
            Cover:
            1. Transaction risk factors
            2. Triggered fraud rules (or state that none were triggered)
            3. XGBoost supervised fraud classification output
            4. Isolation Forest anomaly detection output
            5. Final risk score, decision, and rationale.
            Do NOT invent numbers, do NOT request or mention PII, and do NOT suggest overriding the backend decision.
            """;

    private final ObjectProvider<ChatClient.Builder> chatClientBuilderProvider;
    private final String apiKey;
    private final boolean explanationEnabled;

    public AIExplanationService(
            ObjectProvider<ChatClient.Builder> chatClientBuilderProvider,
            @Value("${spring.ai.google.genai.api-key:}") String apiKey,
            @Value("${payguard.ai.explanation-enabled:true}") boolean explanationEnabled) {
        this.chatClientBuilderProvider = chatClientBuilderProvider;
        this.apiKey = apiKey;
        this.explanationEnabled = explanationEnabled;
    }

    public ExplanationOutput generateExplanation(RiskAssessmentResult assessment) {
        String sanitizedContext = buildMinimizedPromptPayload(assessment);

        if (isGeminiConfigured()) {
            ChatClient.Builder builder = chatClientBuilderProvider.getIfAvailable();
            if (builder != null) {
                try {
                    ChatClient client = builder.defaultSystem(SYSTEM_PROMPT).build();
                    String content = client.prompt()
                            .user(sanitizedContext)
                            .call()
                            .content();
                    if (content != null && !content.isBlank()) {
                        return new ExplanationOutput(content.trim(), true, "GEMINI");
                    }
                } catch (Exception ex) {
                    log.warn("Gemini explanation unavailable, using structured fallback: {}", ex.getMessage());
                }
            }
        }

        return new ExplanationOutput(
                buildStructuredFallbackExplanation(assessment),
                false,
                "STRUCTURED_FALLBACK"
        );
    }

    /**
     * Builds a sanitized prompt payload containing ONLY non-PII risk and model metrics.
     * Excludes emails, names, receiver identifiers, passwords, and JWT tokens.
     */
    public String buildMinimizedPromptPayload(RiskAssessmentResult assessment) {
        RuleEngineReport rules = assessment.getRuleReport();
        TransactionFeatures f = rules != null ? rules.getFeatures() : null;
        MlPredictionResult ml = assessment.getMlPrediction();
        AggregatedRiskResult agg = assessment.getAggregatedRisk();
        DecisionOutcome decision = assessment.getDecisionOutcome();

        List<RuleEvaluationResult> triggered = rules != null && rules.getTriggeredRules() != null
                ? rules.getTriggeredRules()
                : List.of();

        String triggeredSummary = triggered.isEmpty()
                ? "None"
                : triggered.stream()
                .map(r -> String.format("%s (%s, +%s pts): %s",
                        r.getRuleName(), r.getSeverity(), r.getScoreContribution(), r.getDescription()))
                .collect(Collectors.joining("; "));

        String xgbSummary = (ml != null && ml.isAvailable() && ml.getXgboostProbability() != null)
                ? String.format("probability=%.4f, class=%s, modelStatus=%s",
                ml.getXgboostProbability(), ml.getPredictedClass(), ml.getModelStatus())
                : "UNAVAILABLE (ML service offline)";

        String isoSummary = (ml != null && ml.isAvailable() && ml.getAnomalyScore() != null)
                ? String.format("anomalyScore=%.4f, isAnomaly=%s", ml.getAnomalyScore(), ml.getAnomaly())
                : "UNAVAILABLE (ML service offline)";

        return String.format("""
                        Risk Assessment Summary (PII Redacted):
                        - Transaction Amount (INR): %s
                        - Payment Method: %s
                        - New Beneficiary: %s
                        - Transaction Hour: %s (Unusual Hour: %s)
                        - Recent 5m / 1h / 24h Counts: %s / %s / %s
                        - Failed Attempts (24h): %s
                        - Rule Engine Score: %.2f / 100
                        - Triggered Rules: %s
                        - XGBoost Prediction: %s
                        - Isolation Forest Result: %s
                        - Final Aggregated Risk Score: %.2f / 100
                        - Assessment Status: %s
                        - Backend Decision: %s (Resulting Tx Status: %s)
                        - Policy Reason: %s
                        """,
                f != null && f.getAmount() != null ? f.getAmount().toPlainString() : "N/A",
                f != null && f.getPaymentMethod() != null ? f.getPaymentMethod() : "UPI",
                f != null && f.isNewBeneficiary(),
                f != null ? f.getTransactionHour() : "N/A",
                f != null && f.isUnusualHour(),
                f != null ? f.getRecentCount5Min() : 0,
                f != null ? f.getRecentCount1Hour() : 0,
                f != null ? f.getRecentCount24Hours() : 0,
                f != null ? f.getFailedTransactionCount24Hours() : 0,
                agg != null ? agg.getRuleScore() : 0.0,
                triggeredSummary,
                xgbSummary,
                isoSummary,
                agg != null ? agg.getFinalRiskScore() : 0.0,
                agg != null && agg.getAssessmentStatus() != null ? agg.getAssessmentStatus().name() : "UNKNOWN",
                decision != null && decision.getDecision() != null ? decision.getDecision().name() : "UNKNOWN",
                decision != null ? decision.getTransactionStatus() : "UNKNOWN",
                decision != null ? decision.getDecisionReason() : ""
        );
    }

    public String buildStructuredFallbackExplanation(RiskAssessmentResult assessment) {
        RuleEngineReport rules = assessment.getRuleReport();
        TransactionFeatures f = rules != null ? rules.getFeatures() : null;
        MlPredictionResult ml = assessment.getMlPrediction();
        AggregatedRiskResult agg = assessment.getAggregatedRisk();
        DecisionOutcome decision = assessment.getDecisionOutcome();

        List<RuleEvaluationResult> triggered = rules != null && rules.getTriggeredRules() != null
                ? rules.getTriggeredRules()
                : List.of();

        StringBuilder sb = new StringBuilder();
        String decisionName = decision != null && decision.getDecision() != null
                ? decision.getDecision().name()
                : "REVIEW";
        double finalScore = agg != null ? agg.getFinalRiskScore() : 0.0;

        sb.append(String.format("Decision: %s (Final Risk Score: %.2f/100, Assessment Status: %s). ",
                decisionName,
                finalScore,
                agg != null && agg.getAssessmentStatus() != null ? agg.getAssessmentStatus().name() : "UNKNOWN"));

        if (f != null) {
            sb.append(String.format("Risk factors evaluated: amount ₹%s via %s, %s beneficiary, %d recent transactions in 5m (%d in 24h), %d failed attempts in 24h. ",
                    f.getAmount(),
                    f.getPaymentMethod(),
                    f.isNewBeneficiary() ? "new" : "known",
                    f.getRecentCount5Min(),
                    f.getRecentCount24Hours(),
                    f.getFailedTransactionCount24Hours()));
        }

        if (triggered.isEmpty()) {
            sb.append("Triggered rules: None (rule score 0.00/100). ");
        } else {
            String names = triggered.stream()
                    .map(r -> r.getRuleName() + " [" + r.getSeverity() + "]")
                    .collect(Collectors.joining(", "));
            sb.append(String.format("Triggered rules (score %.2f/100): %s. ",
                    agg != null ? agg.getRuleScore() : 0.0, names));
        }

        if (ml != null && ml.isAvailable() && ml.getXgboostProbability() != null && ml.getAnomalyScore() != null) {
            sb.append(String.format("XGBoost predicted %s (probability %.2f%%); Isolation Forest anomaly score %.2f%% (anomaly=%s)%s. ",
                    ml.getPredictedClass(),
                    ml.getXgboostProbability() * 100.0,
                    ml.getAnomalyScore() * 100.0,
                    Boolean.TRUE.equals(ml.getAnomaly()),
                    ml.isFallback() ? " [ML development fallback]" : ""));
        } else {
            sb.append("ML service was unavailable during evaluation, so PayGuard AI applied its safe fallback risk floor rather than assuming zero ML risk. ");
        }

        if (decision != null && decision.getDecisionReason() != null) {
            sb.append("Action rationale: ").append(decision.getDecisionReason());
        }

        return sb.toString().trim();
    }

    private boolean isGeminiConfigured() {
        if (!explanationEnabled || apiKey == null) {
            return false;
        }
        String trimmed = apiKey.trim();
        return !trimmed.isEmpty()
                && !"not-configured".equalsIgnoreCase(trimmed)
                && !"disabled".equalsIgnoreCase(trimmed)
                && !trimmed.startsWith("your_")
                && !trimmed.startsWith("REPLACE_");
    }

    @Data
    @AllArgsConstructor
    public static class ExplanationOutput {
        private final String explanation;
        private final boolean generatedByAi;
        private final String provider;
    }
}
