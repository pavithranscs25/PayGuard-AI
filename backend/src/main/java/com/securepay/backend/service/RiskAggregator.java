package com.securepay.backend.service;

import com.securepay.backend.config.PayGuardRiskProperties;
import com.securepay.backend.fraud.AggregatedRiskResult;
import com.securepay.backend.fraud.AssessmentStatus;
import com.securepay.backend.fraud.MlPredictionResult;
import com.securepay.backend.fraud.RuleEngineReport;
import org.springframework.stereotype.Service;

/**
 * Deterministically combines rule engine severity/score, XGBoost probability,
 * and Isolation Forest anomaly score into a 0-100 risk score.
 */
@Service
public class RiskAggregator {

    private final PayGuardRiskProperties properties;

    public RiskAggregator(PayGuardRiskProperties properties) {
        this.properties = properties;
    }

    public AggregatedRiskResult aggregate(RuleEngineReport ruleReport, MlPredictionResult mlResult) {
        double normalizedRuleScore = clampScore(ruleReport != null ? ruleReport.getRuleScore() : 0.0);

        if (mlResult == null || !mlResult.isAvailable()
                || mlResult.getXgboostProbability() == null
                || mlResult.getAnomalyScore() == null) {
            double fallbackRaw = properties.getMlUnavailableBasePenalty()
                    + properties.getMlUnavailableRuleWeight() * normalizedRuleScore;
            double safeScore = round2(clampScore(Math.max(properties.getMlUnavailableRiskFloor(), fallbackRaw)));

            return AggregatedRiskResult.builder()
                    .ruleScore(round2(normalizedRuleScore))
                    .xgboostProbability(null)
                    .anomalyScore(null)
                    .finalRiskScore(safeScore)
                    .assessmentStatus(AssessmentStatus.INCOMPLETE)
                    .mlAvailable(false)
                    .mlFallbackUsed(false)
                    .modelVersion("UNAVAILABLE")
                    .aggregationSummary(String.format(
                            "ML service unavailable; applied safe fallback policy (rule=%.2f, floor=%.2f, final=%.2f).",
                            normalizedRuleScore, properties.getMlUnavailableRiskFloor(), safeScore))
                    .build();
        }

        double xgbPct = clampScore(mlResult.getXgboostProbability() * 100.0);
        double anomalyPct = clampScore(mlResult.getAnomalyScore() * 100.0);

        double wRule = Math.max(0.0, properties.getRuleWeight());
        double wXgb = Math.max(0.0, properties.getXgboostWeight());
        double wIso = Math.max(0.0, properties.getIsolationForestWeight());
        double weightSum = wRule + wXgb + wIso;
        if (weightSum <= 0.0) {
            wRule = 0.40;
            wXgb = 0.35;
            wIso = 0.25;
            weightSum = 1.0;
        }

        double weightedScore = (wRule * normalizedRuleScore + wXgb * xgbPct + wIso * anomalyPct) / weightSum;
        double finalScore = round2(clampScore(weightedScore));

        AssessmentStatus status = mlResult.isFallback()
                ? AssessmentStatus.ML_FALLBACK
                : AssessmentStatus.COMPLETE;

        return AggregatedRiskResult.builder()
                .ruleScore(round2(normalizedRuleScore))
                .xgboostProbability(round4(mlResult.getXgboostProbability()))
                .anomalyScore(round4(mlResult.getAnomalyScore()))
                .finalRiskScore(finalScore)
                .assessmentStatus(status)
                .mlAvailable(true)
                .mlFallbackUsed(mlResult.isFallback())
                .modelVersion(mlResult.getModelVersion() != null ? mlResult.getModelVersion() : "1.0")
                .aggregationSummary(String.format(
                        "Weighted risk score %.2f from rules (%.2f * %.2f), XGBoost (%.2f * %.2f), Isolation Forest (%.2f * %.2f).",
                        finalScore, normalizedRuleScore, wRule / weightSum,
                        xgbPct, wXgb / weightSum, anomalyPct, wIso / weightSum))
                .build();
    }

    private double clampScore(double val) {
        return Math.max(0.0, Math.min(100.0, val));
    }

    private double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }

    private double round4(double val) {
        return Math.round(val * 10000.0) / 10000.0;
    }
}
