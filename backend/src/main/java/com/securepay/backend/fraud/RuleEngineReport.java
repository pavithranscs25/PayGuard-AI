package com.securepay.backend.fraud;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Combined output of the Java rule-based fraud detection engine.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RuleEngineReport {

    private TransactionFeatures features;
    private List<RuleEvaluationResult> allRules;
    private List<RuleEvaluationResult> triggeredRules;
    private double ruleScore;
    private FraudSeverity highestSeverity;
}
