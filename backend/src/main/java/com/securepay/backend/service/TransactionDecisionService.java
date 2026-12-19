package com.securepay.backend.service;

import com.securepay.backend.config.PayGuardRiskProperties;
import com.securepay.backend.fraud.AggregatedRiskResult;
import com.securepay.backend.fraud.AssessmentStatus;
import com.securepay.backend.fraud.DecisionOutcome;
import com.securepay.backend.fraud.FraudSeverity;
import com.securepay.backend.fraud.RuleEngineReport;
import com.securepay.backend.fraud.TransactionDecision;
import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * Backend-authoritative decision engine mapping aggregated risk scores to ALLOW, VERIFY, HOLD, or BLOCK.
 */
@Service
public class TransactionDecisionService {

    private final PayGuardRiskProperties properties;

    public TransactionDecisionService(PayGuardRiskProperties properties) {
        this.properties = properties;
    }

    public DecisionOutcome decide(AggregatedRiskResult risk, RuleEngineReport ruleReport) {
        double score = risk.getFinalRiskScore();
        FraudSeverity highestRuleSeverity = ruleReport != null && ruleReport.getHighestSeverity() != null
                ? ruleReport.getHighestSeverity()
                : FraudSeverity.NONE;

        if (score <= properties.getAllowMaxScore() && risk.getAssessmentStatus() != AssessmentStatus.INCOMPLETE) {
            return DecisionOutcome.builder()
                    .decision(TransactionDecision.ALLOW)
                    .transactionStatus("SUCCESS")
                    .paymentPermitted(true)
                    .verificationRequired(false)
                    .alertRequired(false)
                    .alertSeverity(highestRuleSeverity)
                    .decisionReason(String.format("Risk score %.2f is within safe threshold (0-%.0f).",
                            score, properties.getAllowMaxScore()))
                    .build();
        }

        if (score <= properties.getVerifyMaxScore()) {
            String reason = risk.getAssessmentStatus() == AssessmentStatus.INCOMPLETE
                    ? String.format("ML service unavailable; safe fallback applied (risk score %.2f requires verification).", score)
                    : String.format("Risk score %.2f falls in verification band (%.0f-%.0f).",
                            score, properties.getAllowMaxScore() + 1, properties.getVerifyMaxScore());

            return DecisionOutcome.builder()
                    .decision(TransactionDecision.VERIFY)
                    .transactionStatus("PENDING")
                    .paymentPermitted(false)
                    .verificationRequired(true)
                    .alertRequired(false)
                    .alertSeverity(FraudSeverity.max(highestRuleSeverity, FraudSeverity.MEDIUM))
                    .decisionReason(reason)
                    .build();
        }

        TransactionDecision highRiskDecision = resolveHighRiskDecision(score);
        String txStatus = highRiskDecision == TransactionDecision.BLOCK ? "BLOCKED" : "HELD";
        FraudSeverity alertSeverity = score >= properties.getHoldMaxScore()
                ? FraudSeverity.CRITICAL
                : FraudSeverity.max(highestRuleSeverity, FraudSeverity.HIGH);

        return DecisionOutcome.builder()
                .decision(highRiskDecision)
                .transactionStatus(txStatus)
                .paymentPermitted(false)
                .verificationRequired(false)
                .alertRequired(true)
                .alertSeverity(alertSeverity)
                .decisionReason(String.format("High risk score %.2f exceeds threshold (%.0f); transaction %s and fraud alert generated.",
                        score, properties.getVerifyMaxScore(), highRiskDecision.name()))
                .build();
    }

    private TransactionDecision resolveHighRiskDecision(double score) {
        String policy = properties.getHighRiskPolicy() != null
                ? properties.getHighRiskPolicy().trim().toUpperCase(Locale.ROOT)
                : "HOLD_OR_BLOCK";

        return switch (policy) {
            case "ALWAYS_BLOCK" -> TransactionDecision.BLOCK;
            case "ALWAYS_HOLD" -> TransactionDecision.HOLD;
            default -> score > properties.getHoldMaxScore()
                    ? TransactionDecision.BLOCK
                    : TransactionDecision.HOLD;
        };
    }
}
