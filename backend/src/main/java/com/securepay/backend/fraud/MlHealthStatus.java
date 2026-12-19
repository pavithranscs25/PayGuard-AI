package com.securepay.backend.fraud;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Health summary of the PayGuard FastAPI ML service.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MlHealthStatus {

    private boolean reachable;
    private String status;
    private boolean modelsLoaded;
    private boolean xgboostLoaded;
    private boolean isolationForestLoaded;
    private boolean fallbackActive;
    private String modelVersion;
    private String modelStatus;
    private String trainedAt;
    private String trainingDataset;
    private String error;
}
