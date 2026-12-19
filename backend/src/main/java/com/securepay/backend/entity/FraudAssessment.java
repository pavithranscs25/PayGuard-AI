package com.securepay.backend.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(
        name = "fraud_assessments",
        indexes = {
                @Index(name = "idx_fa_transaction_id", columnList = "transaction_id"),
                @Index(name = "idx_fa_user_created", columnList = "user_email,created_at"),
                @Index(name = "idx_fa_decision", columnList = "decision")
        }
)
public class FraudAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transaction_id", nullable = false, unique = true, length = 32)
    private String transactionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaction_fk")
    private Transaction transaction;

    @Column(name = "user_email", nullable = false)
    private String userEmail;

    @Column(name = "rule_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal ruleScore;

    @Column(name = "xgboost_probability", precision = 6, scale = 4)
    private BigDecimal xgboostProbability;

    @Column(name = "anomaly_score", precision = 6, scale = 4)
    private BigDecimal anomalyScore;

    @Column(name = "predicted_class", length = 32)
    private String predictedClass;

    @Column(name = "is_anomaly")
    private Boolean anomaly;

    @Column(name = "final_risk_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal finalRiskScore;

    @Column(nullable = false, length = 20)
    private String decision;

    @Column(name = "assessment_status", nullable = false, length = 32)
    private String assessmentStatus;

    @Column(name = "model_version", length = 64)
    private String modelVersion;

    @Column(name = "decision_reason", length = 1000)
    private String decisionReason;

    @Column(name = "triggered_rules_json", columnDefinition = "TEXT")
    private String triggeredRulesJson;

    @Column(name = "ai_explanation", columnDefinition = "TEXT")
    private String aiExplanation;

    @Column(name = "explanation_source", length = 32)
    private String explanationSource;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
