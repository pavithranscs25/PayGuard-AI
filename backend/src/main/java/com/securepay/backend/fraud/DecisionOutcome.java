package com.securepay.backend.fraud;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Output of TransactionDecisionService mapping risk score & signals to payment policy.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DecisionOutcome {

    private TransactionDecision decision;
    private String transactionStatus;
    private boolean paymentPermitted;
    private boolean verificationRequired;
    private boolean alertRequired;
    private FraudSeverity alertSeverity;
    private String decisionReason;
}
