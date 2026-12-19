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
        name = "fraud_alerts",
        indexes = {
                @Index(name = "idx_alert_transaction_id", columnList = "transaction_id"),
                @Index(name = "idx_alert_user_created", columnList = "user_email,created_at"),
                @Index(name = "idx_alert_review_status", columnList = "review_status")
        }
)
public class FraudAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transaction_id", nullable = false, length = 32)
    private String transactionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaction_fk")
    private Transaction transaction;

    @Column(name = "user_email", nullable = false)
    private String userEmail;

    @Column(precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "risk_score", precision = 5, scale = 2)
    private BigDecimal riskScore;

    @Column(nullable = false, length = 20)
    private String severity;

    @Column(name = "detection_reason", length = 1000)
    private String detectionReason;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String explanation;

    @Column(name = "review_status", nullable = false, length = 32)
    private String reviewStatus;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;
}
