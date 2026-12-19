package com.securepay.backend.service;

import com.securepay.backend.config.FraudDetectionProperties;
import com.securepay.backend.fraud.FraudSeverity;
import com.securepay.backend.fraud.RuleEngineReport;
import com.securepay.backend.fraud.RuleEvaluationResult;
import com.securepay.backend.fraud.TransactionFeatures;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/**
 * Deterministic rule engine evaluating six configurable fraud detection rules (A-F).
 */
@Service
public class RuleEngine {

    private final FraudDetectionProperties properties;

    public RuleEngine(FraudDetectionProperties properties) {
        this.properties = properties;
    }

    public RuleEngineReport evaluate(TransactionFeatures features) {
        List<RuleEvaluationResult> rules = List.of(
                evaluateHighValueRule(features),
                evaluateRapidRepeatRule(features),
                evaluateNewBeneficiaryUnusualRule(features),
                evaluateMultipleFailedRule(features),
                evaluateUnusualFrequencyRule(features),
                evaluateAbnormalBehaviourRule(features)
        );

        List<RuleEvaluationResult> triggered = rules.stream()
                .filter(RuleEvaluationResult::isTriggered)
                .toList();

        double totalContribution = rules.stream()
                .filter(RuleEvaluationResult::isTriggered)
                .mapToDouble(RuleEvaluationResult::getScoreContribution)
                .sum();

        double normalizedRuleScore = Math.min(100.0, Math.round(totalContribution * 100.0) / 100.0);

        FraudSeverity highest = triggered.stream()
                .map(RuleEvaluationResult::getSeverity)
                .reduce(FraudSeverity.NONE, FraudSeverity::max);

        return RuleEngineReport.builder()
                .features(features)
                .allRules(rules)
                .triggeredRules(triggered)
                .ruleScore(normalizedRuleScore)
                .highestSeverity(highest)
                .build();
    }

    private RuleEvaluationResult evaluateHighValueRule(TransactionFeatures f) {
        BigDecimal amount = f.getAmount();
        boolean veryHigh = amount.compareTo(properties.getVeryHighValueThreshold()) >= 0;
        boolean high = amount.compareTo(properties.getHighValueThreshold()) >= 0;
        BigDecimal projectedDaily = f.getRecentAmount24Hours().add(amount);
        boolean dailyCapExceeded = projectedDaily.compareTo(properties.getRecentWindowTotalThreshold()) >= 0;

        boolean triggered = veryHigh || high || dailyCapExceeded;
        FraudSeverity severity = FraudSeverity.NONE;
        double score = 0.0;
        String desc;

        if (veryHigh) {
            severity = FraudSeverity.CRITICAL;
            score = 35.0;
            desc = String.format("Transaction amount ₹%s exceeds critical high-value threshold (₹%s).",
                    amount, properties.getVeryHighValueThreshold());
        } else if (high) {
            severity = FraudSeverity.HIGH;
            score = 25.0;
            desc = String.format("Transaction amount ₹%s exceeds high-value threshold (₹%s).",
                    amount, properties.getHighValueThreshold());
        } else if (dailyCapExceeded) {
            severity = FraudSeverity.MEDIUM;
            score = 20.0;
            desc = String.format("24h cumulative transfer volume (₹%s) exceeds threshold (₹%s).",
                    projectedDaily, properties.getRecentWindowTotalThreshold());
        } else {
            desc = String.format("Transaction amount ₹%s is within normal value threshold (₹%s).",
                    amount, properties.getHighValueThreshold());
        }

        return RuleEvaluationResult.builder()
                .ruleId("RULE_A_HIGH_VALUE")
                .ruleName("High-Value Transaction")
                .description(desc)
                .triggered(triggered)
                .severity(severity)
                .scoreContribution(score)
                .build();
    }

    private RuleEvaluationResult evaluateRapidRepeatRule(TransactionFeatures f) {
        int recent5Min = f.getRecentCount5Min();
        long secondsGap = f.getSecondsSinceLastTransaction();
        boolean rapidBurst = recent5Min >= properties.getRapidTxThreshold();
        boolean ultraShortGap = secondsGap >= 0 && secondsGap <= properties.getMinSecondsBetweenTx() && recent5Min >= 2;
        boolean triggered = rapidBurst || ultraShortGap;

        FraudSeverity severity = FraudSeverity.NONE;
        double score = 0.0;
        String desc;

        if (recent5Min >= properties.getRapidTxThreshold() + 2) {
            severity = FraudSeverity.CRITICAL;
            score = 35.0;
            desc = String.format("Severe burst detected: %d transactions within %d minutes.",
                    recent5Min, properties.getRapidWindowMinutes());
        } else if (triggered) {
            severity = FraudSeverity.HIGH;
            score = 28.0;
            desc = String.format("Rapid repeated activity: %d prior transactions within %d minutes (last gap: %ds).",
                    recent5Min, properties.getRapidWindowMinutes(), secondsGap);
        } else {
            desc = String.format("Short-window velocity (%d in %dm) is below rapid repeat threshold (%d).",
                    recent5Min, properties.getRapidWindowMinutes(), properties.getRapidTxThreshold());
        }

        return RuleEvaluationResult.builder()
                .ruleId("RULE_B_RAPID_REPEAT")
                .ruleName("Rapid Repeated Transactions")
                .description(desc)
                .triggered(triggered)
                .severity(severity)
                .scoreContribution(score)
                .build();
    }

    private RuleEvaluationResult evaluateNewBeneficiaryUnusualRule(TransactionFeatures f) {
        boolean unusualAmount = f.getAmount().compareTo(properties.getNewBeneficiaryAmountThreshold()) >= 0
                || (f.getHistoricalTransactionCount() >= 2
                && f.getAmountToAverageRatio() >= properties.getBehaviorMultiplierThreshold());

        boolean triggered = f.isNewBeneficiary() && unusualAmount;

        FraudSeverity severity = FraudSeverity.NONE;
        double score = 0.0;
        String desc;

        if (triggered) {
            boolean extreme = f.getAmount().compareTo(properties.getHighValueThreshold()) >= 0;
            severity = extreme ? FraudSeverity.HIGH : FraudSeverity.MEDIUM;
            score = extreme ? 28.0 : 20.0;
            desc = String.format("Payment of ₹%s to a first-time beneficiary exceeds unusual threshold (₹%s).",
                    f.getAmount(), properties.getNewBeneficiaryAmountThreshold());
        } else if (f.isNewBeneficiary()) {
            desc = String.format("New beneficiary transfer of ₹%s is within safe starter threshold (₹%s).",
                    f.getAmount(), properties.getNewBeneficiaryAmountThreshold());
        } else {
            desc = "Beneficiary has verified prior completed transaction history.";
        }

        return RuleEvaluationResult.builder()
                .ruleId("RULE_C_NEW_BENEFICIARY")
                .ruleName("New Beneficiary Unusual Amount")
                .description(desc)
                .triggered(triggered)
                .severity(severity)
                .scoreContribution(score)
                .build();
    }

    private RuleEvaluationResult evaluateMultipleFailedRule(TransactionFeatures f) {
        int failedCount = f.getFailedTransactionCount24Hours();
        boolean triggered = failedCount >= properties.getFailedTxThreshold();

        FraudSeverity severity = FraudSeverity.NONE;
        double score = 0.0;
        String desc;

        if (failedCount >= properties.getFailedTxThreshold() + 2) {
            severity = FraudSeverity.CRITICAL;
            score = 30.0;
            desc = String.format("%d failed/blocked attempts in last %dh exceed critical tolerance.",
                    failedCount, properties.getFailedTxWindowHours());
        } else if (triggered) {
            severity = FraudSeverity.HIGH;
            score = 22.0;
            desc = String.format("%d recent failed/blocked attempts in last %dh indicate suspicious retries.",
                    failedCount, properties.getFailedTxWindowHours());
        } else {
            desc = String.format("Recent failed/blocked count (%d) is below threshold (%d).",
                    failedCount, properties.getFailedTxThreshold());
        }

        return RuleEvaluationResult.builder()
                .ruleId("RULE_D_MULTIPLE_FAILURES")
                .ruleName("Multiple Failed Transactions")
                .description(desc)
                .triggered(triggered)
                .severity(severity)
                .scoreContribution(score)
                .build();
    }

    private RuleEvaluationResult evaluateUnusualFrequencyRule(TransactionFeatures f) {
        boolean hourlyExceeded = f.getRecentCount1Hour() >= properties.getHourlyTxFrequencyThreshold();
        boolean dailyExceeded = f.getRecentCount24Hours() >= properties.getDailyTxFrequencyThreshold();
        boolean triggered = hourlyExceeded || dailyExceeded;

        FraudSeverity severity = FraudSeverity.NONE;
        double score = 0.0;
        String desc;

        if (hourlyExceeded && dailyExceeded) {
            severity = FraudSeverity.HIGH;
            score = 25.0;
            desc = String.format("Both 1h (%d) and 24h (%d) transaction frequencies exceed thresholds (%d/%d).",
                    f.getRecentCount1Hour(), f.getRecentCount24Hours(),
                    properties.getHourlyTxFrequencyThreshold(), properties.getDailyTxFrequencyThreshold());
        } else if (hourlyExceeded) {
            severity = FraudSeverity.MEDIUM;
            score = 18.0;
            desc = String.format("Hourly transaction count (%d) exceeds threshold (%d).",
                    f.getRecentCount1Hour(), properties.getHourlyTxFrequencyThreshold());
        } else if (dailyExceeded) {
            severity = FraudSeverity.MEDIUM;
            score = 15.0;
            desc = String.format("24h transaction count (%d) exceeds daily frequency threshold (%d).",
                    f.getRecentCount24Hours(), properties.getDailyTxFrequencyThreshold());
        } else {
            desc = String.format("Transaction frequency (%d/1h, %d/24h) is within normal operating limits.",
                    f.getRecentCount1Hour(), f.getRecentCount24Hours());
        }

        return RuleEvaluationResult.builder()
                .ruleId("RULE_E_UNUSUAL_FREQUENCY")
                .ruleName("Unusual Transaction Frequency")
                .description(desc)
                .triggered(triggered)
                .severity(severity)
                .scoreContribution(score)
                .build();
    }

    private RuleEvaluationResult evaluateAbnormalBehaviourRule(TransactionFeatures f) {
        boolean ratioSpike = f.getHistoricalTransactionCount() >= 2
                && f.getAmountToAverageRatio() >= properties.getBehaviorMultiplierThreshold();
        boolean lateNightElevated = f.isUnusualHour()
                && f.getAmount().compareTo(properties.getUnusualHourMinAmount()) >= 0;
        boolean receiverDispersion = f.getDistinctReceivers24Hours() >= properties.getDistinctReceivers24hThreshold();

        int signalCount = (ratioSpike ? 1 : 0) + (lateNightElevated ? 1 : 0) + (receiverDispersion ? 1 : 0);
        boolean triggered = signalCount > 0;

        FraudSeverity severity = FraudSeverity.NONE;
        double score = 0.0;
        String desc;

        if (signalCount >= 2) {
            severity = FraudSeverity.HIGH;
            score = 28.0;
            desc = String.format("Multiple behavioral anomalies: %.2fx historical avg, unusual hour=%s, %d receivers in 24h.",
                    f.getAmountToAverageRatio(), f.isUnusualHour(), f.getDistinctReceivers24Hours());
        } else if (ratioSpike) {
            severity = FraudSeverity.MEDIUM;
            score = 20.0;
            desc = String.format("Amount ₹%s is %.2fx the sender's historical average (₹%s).",
                    f.getAmount(), f.getAmountToAverageRatio(), f.getHistoricalAverageAmount());
        } else if (lateNightElevated) {
            severity = FraudSeverity.MEDIUM;
            score = 16.0;
            desc = String.format("Elevated payment of ₹%s initiated during unusual hours (%02d:00).",
                    f.getAmount(), f.getTransactionHour());
        } else if (receiverDispersion) {
            severity = FraudSeverity.MEDIUM;
            score = 16.0;
            desc = String.format("Sender transferred to %d distinct receivers within 24 hours.",
                    f.getDistinctReceivers24Hours());
        } else {
            desc = "Sender behavioral profile matches historical baseline.";
        }

        return RuleEvaluationResult.builder()
                .ruleId("RULE_F_ABNORMAL_BEHAVIOUR")
                .ruleName("Abnormal Transaction Behaviour")
                .description(desc)
                .triggered(triggered)
                .severity(severity)
                .scoreContribution(score)
                .build();
    }
}
