package com.securepay.backend.dto;

import com.securepay.backend.entity.IntegrityAuditLog;
import com.securepay.backend.fraud.RuleEvaluationResult;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionDetailsResponse {

    private TransactionResponse transaction;
    private FraudAssessmentDetail fraudAssessment;
    private IntegrityDetail integrity;
    private List<FraudAlertResponse> alerts;
    private List<IntegrityAuditLog> verificationHistory;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FraudAssessmentDetail {
        private BigDecimal ruleScore;
        private BigDecimal xgboostProbability;
        private BigDecimal anomalyScore;
        private String predictedClass;
        private Boolean anomaly;
        private BigDecimal finalRiskScore;
        private String decision;
        private String assessmentStatus;
        private String modelVersion;
        private String decisionReason;
        private String aiExplanation;
        private String explanationSource;
        private List<RuleEvaluationResult> rules;
        private LocalDateTime createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IntegrityDetail {
        private String integrityStatus;
        private String storedHash;
        private String snapshotHash;
        private String currentComputedHash;
        private boolean snapshotPresent;
        private String changedFields;
    }
}
