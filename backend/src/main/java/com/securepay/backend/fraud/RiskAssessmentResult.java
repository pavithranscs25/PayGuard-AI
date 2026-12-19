package com.securepay.backend.fraud;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Complete pre-transaction PayGuard AI assessment output.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RiskAssessmentResult {

    private RuleEngineReport ruleReport;
    private MlPredictionResult mlPrediction;
    private AggregatedRiskResult aggregatedRisk;
    private DecisionOutcome decisionOutcome;
    private String aiExplanation;
    private boolean explanationFromAi;
}
