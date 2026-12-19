package com.securepay.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardSummaryResponse {

    private long totalTransactions;
    private long successfulTransactions;
    private long pendingTransactions;
    private long blockedTransactions;
    private long heldTransactions;
    private long suspiciousTransactions;
    private long totalFraudAlerts;
    private long openFraudAlerts;
    private long validIntegrityRecords;
    private long tamperedTransactionRecords;
    private BigDecimal totalAmountSent;
    private boolean mlServiceReachable;
    private String mlServiceStatus;
    private String mlModelVersion;
}
