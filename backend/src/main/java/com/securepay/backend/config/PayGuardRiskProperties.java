package com.securepay.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configurable weights, decision thresholds, and fallback policy for RiskAggregator and Decision Engine.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "payguard.risk")
public class PayGuardRiskProperties {

    private double ruleWeight = 0.40;
    private double xgboostWeight = 0.35;
    private double isolationForestWeight = 0.25;

    private double allowMaxScore = 30.0;
    private double verifyMaxScore = 70.0;
    private double holdMaxScore = 85.0;

    /**
     * Policy for high-risk band (71-100): HOLD_OR_BLOCK (71-85 HOLD, >85 BLOCK),
     * ALWAYS_HOLD, or ALWAYS_BLOCK.
     */
    private String highRiskPolicy = "HOLD_OR_BLOCK";

    /**
     * Safe fallback parameters applied when the ML service is unavailable.
     * Ensures missing ML predictions are never treated as zero risk.
     */
    private double mlUnavailableBasePenalty = 35.0;
    private double mlUnavailableRuleWeight = 0.65;
    private double mlUnavailableRiskFloor = 35.0;
}
