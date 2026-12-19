package com.securepay.backend.fraud;

/**
 * Deterministic backend transaction authorization decisions.
 */
public enum TransactionDecision {
    ALLOW,
    VERIFY,
    HOLD,
    BLOCK
}
