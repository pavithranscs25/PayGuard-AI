package com.securepay.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FraudAlertResponse {

    private Long id;
    private String transactionId;
    private BigDecimal amount;
    private BigDecimal riskScore;
    private String severity;
    private String detectionReason;
    private String explanation;
    private String reviewStatus;
    private LocalDateTime createdAt;
    private LocalDateTime reviewedAt;
}
