package com.securepay.backend.fraud;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Evaluation outcome of a single PayGuard AI fraud rule.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RuleEvaluationResult {

    private String ruleId;
    private String ruleName;
    private String description;
    private boolean triggered;
    private FraudSeverity severity;
    private double scoreContribution;
}
