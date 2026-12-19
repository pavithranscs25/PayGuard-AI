package com.securepay.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Configurable thresholds and parameters for PayGuard AI fraud detection.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "payguard.fraud")
public class FraudDetectionProperties {

    private BigDecimal highValueThreshold = new BigDecimal("25000.00");
    private BigDecimal veryHighValueThreshold = new BigDecimal("75000.00");
    private BigDecimal recentWindowTotalThreshold = new BigDecimal("100000.00");
    private BigDecimal newBeneficiaryAmountThreshold = new BigDecimal("10000.00");

    private int rapidWindowMinutes = 5;
    private int rapidTxThreshold = 3;
    private int minSecondsBetweenTx = 20;

    private int hourlyTxFrequencyThreshold = 6;
    private int dailyTxFrequencyThreshold = 15;

    private int failedTxWindowHours = 24;
    private int failedTxThreshold = 2;

    private double behaviorMultiplierThreshold = 3.0;
    private int distinctReceivers24hThreshold = 4;
    private int unusualHourStart = 0;
    private int unusualHourEnd = 5;
    private BigDecimal unusualHourMinAmount = new BigDecimal("5000.00");
}
