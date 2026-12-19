package com.securepay.backend.fraud;

/**
 * Completeness state of a PayGuard AI fraud risk assessment.
 */
public enum AssessmentStatus {
    COMPLETE,
    ML_FALLBACK,
    INCOMPLETE
}
