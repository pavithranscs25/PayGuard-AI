package com.securepay.backend.fraud;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Engineered numerical and behavioral features extracted for a transaction.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionFeatures {

    private BigDecimal amount;
    private double logAmount;

    private int recentCount5Min;
    private int recentCount1Hour;
    private int recentCount24Hours;

    private BigDecimal recentAmount5Min;
    private BigDecimal recentAmount1Hour;
    private BigDecimal recentAmount24Hours;

    private boolean newBeneficiary;
    private int priorBeneficiaryTxCount;

    private LocalDateTime transactionTime;
    private int transactionHour;
    private boolean unusualHour;
    private long secondsSinceLastTransaction;

    private int failedTransactionCount24Hours;
    private int blockedOrHeldCount24Hours;

    private long historicalTransactionCount;
    private BigDecimal historicalTotalAmount;
    private BigDecimal historicalAverageAmount;
    private BigDecimal historicalMaxAmount;

    private double transactionsPerHour24h;
    private double amountToAverageRatio;
    private double amountToMaxRatio;
    private int distinctReceivers24Hours;

    private String paymentMethod;
    private boolean firstTransaction;
}
