package com.securepay.backend.fraud;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Normalized deterministic risk score aggregation result.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AggregatedRiskResult {

    private double ruleScore;
    private Double xgboostProbability;
    private Double anomalyScore;
    private double finalRiskScore;
    private AssessmentStatus assessmentStatus;
    private boolean mlAvailable;
    private boolean mlFallbackUsed;
    private String modelVersion;
    private String aggregationSummary;
}
