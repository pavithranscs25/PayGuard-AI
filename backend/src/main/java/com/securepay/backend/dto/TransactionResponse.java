package com.securepay.backend.dto;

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
public class TransactionResponse {

    private String transactionId;
    private String sender;
    private String receiver;
    private String receiverUpi;
    private BigDecimal amount;
    private String remarks;
    private String paymentMethod;
    private String status;
    private LocalDateTime timestamp;
    private String integrityHash;

    // PayGuard AI integrated fields
    private Double ruleScore;
    private Double xgboostProbability;
    private Double anomalyScore;
    private String predictedClass;
    private Boolean anomaly;
    private Double riskScore;
    private String decision;
    private String assessmentStatus;
    private String modelVersion;
    private String aiExplanation;
    private Boolean explanationFromAi;
    private String decisionReason;
    private List<RuleEvaluationResult> triggeredRules;
    private Boolean alertCreated;
    private Boolean idempotentReplay;
    private String integrityStatus;
}
