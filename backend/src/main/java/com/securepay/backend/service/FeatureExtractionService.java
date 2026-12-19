package com.securepay.backend.service;

import com.securepay.backend.config.FraudDetectionProperties;
import com.securepay.backend.entity.Transaction;
import com.securepay.backend.fraud.TransactionFeatures;
import com.securepay.backend.repository.TransactionRepository;
import com.securepay.backend.security.HashUtil;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Extracts behavioral, velocity, and historical features for pre-transaction fraud scoring.
 */
@Service
public class FeatureExtractionService {

    private final TransactionRepository transactionRepository;
    private final FraudDetectionProperties properties;

    public FeatureExtractionService(TransactionRepository transactionRepository,
                                    FraudDetectionProperties properties) {
        this.transactionRepository = transactionRepository;
        this.properties = properties;
    }

    public TransactionFeatures extractFeatures(String userEmail,
                                               String receiver,
                                               BigDecimal amount,
                                               String paymentMethod,
                                               LocalDateTime referenceTime) {
        return extractFeatures(userEmail, receiver, amount, paymentMethod, referenceTime, null);
    }

    public TransactionFeatures extractFeatures(String userEmail,
                                               String receiver,
                                               BigDecimal amount,
                                               String paymentMethod,
                                               LocalDateTime referenceTime,
                                               String excludeTransactionId) {
        LocalDateTime evalTime = referenceTime != null ? referenceTime : LocalDateTime.now();
        BigDecimal normalizedAmount = HashUtil.normalizeAmount(amount);
        String normalizedReceiver = normalizeReceiver(receiver);
        String normalizedMethod = (paymentMethod != null && !paymentMethod.isBlank())
                ? paymentMethod.trim().toUpperCase(Locale.ROOT)
                : "UPI";

        List<Transaction> allUserTransactions = transactionRepository
                .findByUserEmailOrderByTimestampDescIdDesc(userEmail);

        List<Transaction> priorTransactions = allUserTransactions.stream()
                .filter(tx -> excludeTransactionId == null || !excludeTransactionId.equals(tx.getTransactionId()))
                .filter(tx -> tx.getTimestamp() == null || !tx.getTimestamp().isAfter(evalTime))
                .toList();

        LocalDateTime rapidCutoff = evalTime.minusMinutes(properties.getRapidWindowMinutes());
        LocalDateTime oneHourCutoff = evalTime.minusHours(1);
        LocalDateTime twentyFourHourCutoff = evalTime.minusHours(24);
        LocalDateTime failedCutoff = evalTime.minusHours(properties.getFailedTxWindowHours());

        int recentCount5Min = 0;
        int recentCount1Hour = 0;
        int recentCount24Hours = 0;
        BigDecimal recentAmount5Min = BigDecimal.ZERO;
        BigDecimal recentAmount1Hour = BigDecimal.ZERO;
        BigDecimal recentAmount24Hours = BigDecimal.ZERO;

        int failedCount24h = 0;
        int blockedOrHeldCount24h = 0;
        int priorBeneficiaryTxCount = 0;

        long completedCount = 0;
        BigDecimal completedTotal = BigDecimal.ZERO;
        BigDecimal completedMax = BigDecimal.ZERO;
        Set<String> receivers24h = new HashSet<>();
        long secondsSinceLast = -1L;

        for (Transaction tx : priorTransactions) {
            LocalDateTime ts = tx.getTimestamp();
            BigDecimal txAmount = HashUtil.normalizeAmount(tx.getAmount());
            String status = tx.getStatus() != null ? tx.getStatus().trim().toUpperCase(Locale.ROOT) : "";

            if (ts != null) {
                long gapSeconds = Math.max(0L, Duration.between(ts, evalTime).getSeconds());
                if (secondsSinceLast < 0 || gapSeconds < secondsSinceLast) {
                    secondsSinceLast = gapSeconds;
                }

                if (!ts.isBefore(rapidCutoff)) {
                    recentCount5Min++;
                    recentAmount5Min = recentAmount5Min.add(txAmount);
                }
                if (!ts.isBefore(oneHourCutoff)) {
                    recentCount1Hour++;
                    recentAmount1Hour = recentAmount1Hour.add(txAmount);
                }
                if (!ts.isBefore(twentyFourHourCutoff)) {
                    recentCount24Hours++;
                    recentAmount24Hours = recentAmount24Hours.add(txAmount);
                    receivers24h.add(normalizeReceiver(tx.getReceiver()));
                    if ("BLOCKED".equals(status) || "HELD".equals(status)) {
                        blockedOrHeldCount24h++;
                    }
                }
                if (!ts.isBefore(failedCutoff)
                        && ("FAILED".equals(status) || "BLOCKED".equals(status) || "HELD".equals(status))) {
                    failedCount24h++;
                }
            }

            if ("SUCCESS".equals(status)) {
                completedCount++;
                completedTotal = completedTotal.add(txAmount);
                if (txAmount.compareTo(completedMax) > 0) {
                    completedMax = txAmount;
                }
                if (normalizedReceiver.equals(normalizeReceiver(tx.getReceiver()))) {
                    priorBeneficiaryTxCount++;
                }
            }
        }

        BigDecimal historicalAvg = completedCount > 0
                ? completedTotal.divide(BigDecimal.valueOf(completedCount), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        double amountToAvgRatio = historicalAvg.compareTo(BigDecimal.ZERO) > 0
                ? normalizedAmount.divide(historicalAvg, 4, RoundingMode.HALF_UP).doubleValue()
                : 1.0;

        double amountToMaxRatio = completedMax.compareTo(BigDecimal.ZERO) > 0
                ? normalizedAmount.divide(completedMax, 4, RoundingMode.HALF_UP).doubleValue()
                : 1.0;

        int txHour = evalTime.getHour();
        boolean unusualHour = isHourInRange(txHour, properties.getUnusualHourStart(), properties.getUnusualHourEnd());

        return TransactionFeatures.builder()
                .amount(normalizedAmount)
                .logAmount(Math.log1p(normalizedAmount.doubleValue()))
                .recentCount5Min(recentCount5Min)
                .recentCount1Hour(recentCount1Hour)
                .recentCount24Hours(recentCount24Hours)
                .recentAmount5Min(HashUtil.normalizeAmount(recentAmount5Min))
                .recentAmount1Hour(HashUtil.normalizeAmount(recentAmount1Hour))
                .recentAmount24Hours(HashUtil.normalizeAmount(recentAmount24Hours))
                .newBeneficiary(priorBeneficiaryTxCount == 0)
                .priorBeneficiaryTxCount(priorBeneficiaryTxCount)
                .transactionTime(evalTime)
                .transactionHour(txHour)
                .unusualHour(unusualHour)
                .secondsSinceLastTransaction(secondsSinceLast)
                .failedTransactionCount24Hours(failedCount24h)
                .blockedOrHeldCount24Hours(blockedOrHeldCount24h)
                .historicalTransactionCount(completedCount)
                .historicalTotalAmount(HashUtil.normalizeAmount(completedTotal))
                .historicalAverageAmount(historicalAvg)
                .historicalMaxAmount(HashUtil.normalizeAmount(completedMax))
                .transactionsPerHour24h(recentCount24Hours / 24.0)
                .amountToAverageRatio(amountToAvgRatio)
                .amountToMaxRatio(amountToMaxRatio)
                .distinctReceivers24Hours(receivers24h.size())
                .paymentMethod(normalizedMethod)
                .firstTransaction(priorTransactions.isEmpty())
                .build();
    }

    private String normalizeReceiver(String receiver) {
        return receiver == null ? "" : receiver.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isHourInRange(int hour, int start, int end) {
        if (start <= end) {
            return hour >= start && hour <= end;
        }
        return hour >= start || hour <= end;
    }
}
