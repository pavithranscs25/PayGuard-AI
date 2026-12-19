package com.securepay.backend.fraud;

/**
 * Severity levels used by PayGuard AI fraud rules and alerts.
 */
public enum FraudSeverity {
    NONE(0),
    LOW(1),
    MEDIUM(2),
    HIGH(3),
    CRITICAL(4);

    private final int rank;

    FraudSeverity(int rank) {
        this.rank = rank;
    }

    public int getRank() {
        return rank;
    }

    public static FraudSeverity max(FraudSeverity a, FraudSeverity b) {
        if (a == null) {
            return b == null ? NONE : b;
        }
        if (b == null) {
            return a;
        }
        return a.rank >= b.rank ? a : b;
    }
}
