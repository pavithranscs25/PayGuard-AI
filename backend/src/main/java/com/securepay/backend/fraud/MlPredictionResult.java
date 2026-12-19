package com.securepay.backend.fraud;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Result returned by the PayGuard FastAPI ML microservice (or unavailable marker).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MlPredictionResult {

    private boolean available;
    private Double xgboostProbability;
    private String predictedClass;
    private Double anomalyScore;
    private Boolean anomaly;
    private String modelVersion;
    private String modelStatus;
    private boolean fallback;
    private String note;

    public static MlPredictionResult unavailable(String reason) {
        return MlPredictionResult.builder()
                .available(false)
                .xgboostProbability(null)
                .predictedClass("UNAVAILABLE")
                .anomalyScore(null)
                .anomaly(null)
                .modelVersion("UNAVAILABLE")
                .modelStatus("UNAVAILABLE")
                .fallback(false)
                .note(reason)
                .build();
    }
}
