package com.securepay.backend.service;

import com.securepay.backend.config.PayGuardMlProperties;
import com.securepay.backend.fraud.MlHealthStatus;
import com.securepay.backend.fraud.MlPredictionResult;
import com.securepay.backend.fraud.TransactionFeatures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * REST/JSON client for communicating with the PayGuard FastAPI ML microservice.
 */
@Service
public class PayGuardMlClient {

    private static final Logger log = LoggerFactory.getLogger(PayGuardMlClient.class);
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};

    private final PayGuardMlProperties properties;
    private final RestClient restClient;

    public PayGuardMlClient(PayGuardMlProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()));
        requestFactory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMs()));

        this.restClient = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    public MlPredictionResult predict(TransactionFeatures features) {
        if (!properties.isEnabled()) {
            return MlPredictionResult.unavailable("ML microservice integration is disabled by configuration");
        }

        try {
            Map<String, Object> payload = buildFeaturePayload(features);
            Map<String, Object> response = restClient.post()
                    .uri("/predict")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(MAP_TYPE);

            if (response == null || !response.containsKey("xgboostProbability") || !response.containsKey("anomalyScore")) {
                return MlPredictionResult.unavailable("ML microservice returned incomplete prediction payload");
            }

            Double xgbProb = toDouble(response.get("xgboostProbability"));
            Double anomalyScore = toDouble(response.get("anomalyScore"));
            if (xgbProb == null || anomalyScore == null) {
                return MlPredictionResult.unavailable("ML microservice returned non-numeric risk probabilities");
            }

            return MlPredictionResult.builder()
                    .available(true)
                    .xgboostProbability(clampUnit(xgbProb))
                    .predictedClass(String.valueOf(response.getOrDefault("predictedClass", xgbProb >= 0.5 ? "FRAUD" : "LEGITIMATE")))
                    .anomalyScore(clampUnit(anomalyScore))
                    .anomaly(toBoolean(response.get("isAnomaly")))
                    .modelVersion(String.valueOf(response.getOrDefault("modelVersion", "1.0")))
                    .modelStatus(String.valueOf(response.getOrDefault("modelStatus", "TRAINED")))
                    .fallback(Boolean.TRUE.equals(toBoolean(response.get("isFallback"))))
                    .note(response.get("note") != null ? String.valueOf(response.get("note")) : null)
                    .build();
        } catch (Exception ex) {
            log.warn("PayGuard ML service unavailable during /predict: {}", ex.getMessage());
            return MlPredictionResult.unavailable("ML service unavailable: " + ex.getMessage());
        }
    }

    public MlHealthStatus checkHealth() {
        if (!properties.isEnabled()) {
            return MlHealthStatus.builder()
                    .reachable(false)
                    .status("DISABLED")
                    .error("ML microservice disabled in configuration")
                    .build();
        }

        try {
            Map<String, Object> body = restClient.get()
                    .uri("/health")
                    .retrieve()
                    .body(MAP_TYPE);

            if (body == null) {
                return MlHealthStatus.builder()
                        .reachable(false)
                        .status("UNREACHABLE")
                        .error("Empty health response")
                        .build();
            }

            return MlHealthStatus.builder()
                    .reachable(true)
                    .status(String.valueOf(body.getOrDefault("status", "UP")))
                    .modelsLoaded(Boolean.TRUE.equals(toBoolean(body.get("modelsLoaded"))))
                    .xgboostLoaded(Boolean.TRUE.equals(toBoolean(body.get("xgboostLoaded"))))
                    .isolationForestLoaded(Boolean.TRUE.equals(toBoolean(body.get("isolationForestLoaded"))))
                    .fallbackActive(Boolean.TRUE.equals(toBoolean(body.get("isFallback"))))
                    .modelVersion(body.get("modelVersion") != null ? String.valueOf(body.get("modelVersion")) : null)
                    .modelStatus(body.get("modelStatus") != null ? String.valueOf(body.get("modelStatus")) : null)
                    .trainedAt(body.get("trainedAt") != null ? String.valueOf(body.get("trainedAt")) : null)
                    .trainingDataset(body.get("trainingDataset") != null ? String.valueOf(body.get("trainingDataset")) : null)
                    .error(body.get("loadError") != null ? String.valueOf(body.get("loadError")) : null)
                    .build();
        } catch (Exception ex) {
            log.warn("PayGuard ML service health check failed: {}", ex.getMessage());
            return MlHealthStatus.builder()
                    .reachable(false)
                    .status("DOWN")
                    .error(ex.getMessage())
                    .build();
        }
    }

    private Map<String, Object> buildFeaturePayload(TransactionFeatures f) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("amount", f.getAmount() != null ? f.getAmount().doubleValue() : 0.0);
        map.put("recentCount5Min", f.getRecentCount5Min());
        map.put("recentCount1Hour", f.getRecentCount1Hour());
        map.put("recentCount24Hours", f.getRecentCount24Hours());
        map.put("recentAmount5Min", f.getRecentAmount5Min() != null ? f.getRecentAmount5Min().doubleValue() : 0.0);
        map.put("recentAmount1Hour", f.getRecentAmount1Hour() != null ? f.getRecentAmount1Hour().doubleValue() : 0.0);
        map.put("recentAmount24Hours", f.getRecentAmount24Hours() != null ? f.getRecentAmount24Hours().doubleValue() : 0.0);
        map.put("newBeneficiary", f.isNewBeneficiary());
        map.put("transactionHour", f.getTransactionHour());
        map.put("unusualHour", f.isUnusualHour());
        map.put("secondsSinceLastTransaction", f.getSecondsSinceLastTransaction());
        map.put("failedTransactionCount24Hours", f.getFailedTransactionCount24Hours());
        map.put("blockedOrHeldCount24Hours", f.getBlockedOrHeldCount24Hours());
        map.put("historicalTransactionCount", f.getHistoricalTransactionCount());
        map.put("historicalAverageAmount", f.getHistoricalAverageAmount() != null ? f.getHistoricalAverageAmount().doubleValue() : 0.0);
        map.put("historicalMaxAmount", f.getHistoricalMaxAmount() != null ? f.getHistoricalMaxAmount().doubleValue() : 0.0);
        map.put("transactionsPerHour24h", f.getTransactionsPerHour24h());
        map.put("amountToAverageRatio", f.getAmountToAverageRatio());
        map.put("distinctReceivers24Hours", f.getDistinctReceivers24Hours());
        map.put("firstTransaction", f.isFirstTransaction());
        map.put("paymentMethod", f.getPaymentMethod() != null ? f.getPaymentMethod() : "UPI");
        return map;
    }

    private Double toDouble(Object value) {
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        if (value instanceof String s) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private Boolean toBoolean(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof String s) {
            return Boolean.parseBoolean(s);
        }
        return null;
    }

    private double clampUnit(double val) {
        return Math.max(0.0, Math.min(1.0, val));
    }
}
