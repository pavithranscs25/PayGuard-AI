package com.securepay.backend.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.securepay.backend.dto.PaymentRequest;
import com.securepay.backend.dto.PaymentVerificationRequest;
import com.securepay.backend.dto.TransactionResponse;
import com.securepay.backend.entity.FraudAlert;
import com.securepay.backend.entity.FraudAssessment;
import com.securepay.backend.entity.IntegritySnapshot;
import com.securepay.backend.entity.ModelMetadata;
import com.securepay.backend.entity.Transaction;
import com.securepay.backend.entity.User;
import com.securepay.backend.fraud.AggregatedRiskResult;
import com.securepay.backend.fraud.DecisionOutcome;
import com.securepay.backend.fraud.MlPredictionResult;
import com.securepay.backend.fraud.RiskAssessmentResult;
import com.securepay.backend.fraud.RuleEvaluationResult;
import com.securepay.backend.fraud.TransactionDecision;
import com.securepay.backend.repository.FraudAlertRepository;
import com.securepay.backend.repository.FraudAssessmentRepository;
import com.securepay.backend.repository.IntegritySnapshotRepository;
import com.securepay.backend.repository.ModelMetadataRepository;
import com.securepay.backend.repository.TransactionRepository;
import com.securepay.backend.repository.UserRepository;
import com.securepay.backend.security.HashUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final TransactionRepository transactionRepository;
    private final IntegritySnapshotRepository snapshotRepository;
    private final UserRepository userRepository;
    private final RiskAssessmentService riskAssessmentService;
    private final FraudAssessmentRepository fraudAssessmentRepository;
    private final FraudAlertRepository fraudAlertRepository;
    private final ModelMetadataRepository modelMetadataRepository;
    private final IntegrityService integrityService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PaymentService(TransactionRepository transactionRepository,
                          IntegritySnapshotRepository snapshotRepository,
                          UserRepository userRepository,
                          RiskAssessmentService riskAssessmentService,
                          FraudAssessmentRepository fraudAssessmentRepository,
                          FraudAlertRepository fraudAlertRepository,
                          ModelMetadataRepository modelMetadataRepository,
                          IntegrityService integrityService) {
        this.transactionRepository = transactionRepository;
        this.snapshotRepository = snapshotRepository;
        this.userRepository = userRepository;
        this.riskAssessmentService = riskAssessmentService;
        this.fraudAssessmentRepository = fraudAssessmentRepository;
        this.fraudAlertRepository = fraudAlertRepository;
        this.modelMetadataRepository = modelMetadataRepository;
        this.integrityService = integrityService;
    }

    @Transactional
    public TransactionResponse createPayment(String userEmail, PaymentRequest request) {
        return createPayment(userEmail, request, null);
    }

    @Transactional
    public TransactionResponse createPayment(String userEmail, PaymentRequest request, String headerIdempotencyKey) {
        User senderUser = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        String effectiveIdempotencyKey = resolveIdempotencyKey(headerIdempotencyKey, request.getIdempotencyKey());
        if (effectiveIdempotencyKey != null) {
            Transaction existing = transactionRepository
                    .findByUserEmailAndIdempotencyKey(senderUser.getEmail(), effectiveIdempotencyKey)
                    .orElse(null);
            if (existing != null) {
                FraudAssessment existingAssessment = fraudAssessmentRepository
                        .findByTransactionId(existing.getTransactionId())
                        .orElse(null);
                return toResponse(existing, existingAssessment, true);
            }
        }

        String transactionId = generateUniqueTransactionId();
        String senderName = senderUser.getName() != null && !senderUser.getName().isBlank()
                ? senderUser.getName()
                : senderUser.getEmail();
        String receiverName = request.getReceiver().trim();
        BigDecimal normalizedAmount = HashUtil.normalizeAmount(request.getAmount());
        String paymentMethod = (request.getPaymentMethod() != null && !request.getPaymentMethod().isBlank())
                ? request.getPaymentMethod().trim().toUpperCase(Locale.ROOT)
                : "UPI";
        LocalDateTime timestamp = HashUtil.normalizeTimestamp(LocalDateTime.now());

        // Step 4-13: Run PayGuard AI pre-transaction fraud assessment
        RiskAssessmentResult assessmentResult = riskAssessmentService.assessTransaction(
                senderUser.getEmail(),
                receiverName,
                normalizedAmount,
                paymentMethod,
                timestamp
        );

        DecisionOutcome decision = assessmentResult.getDecisionOutcome();
        AggregatedRiskResult risk = assessmentResult.getAggregatedRisk();
        MlPredictionResult ml = assessmentResult.getMlPrediction();

        String status = decision.getTransactionStatus();
        String integrityHash = null;

        // Step 14-18: Only ALLOW -> SUCCESS generates SHA-256 fingerprint and IntegritySnapshot
        if (decision.isPaymentPermitted() && decision.getDecision() == TransactionDecision.ALLOW) {
            status = "SUCCESS";
            integrityHash = HashUtil.computeTransactionHash(
                    transactionId,
                    senderName,
                    receiverName,
                    normalizedAmount,
                    status,
                    timestamp
            );
        }

        Transaction transaction = new Transaction();
        transaction.setTransactionId(transactionId);
        transaction.setUserEmail(senderUser.getEmail());
        transaction.setSender(senderName);
        transaction.setReceiver(receiverName);
        transaction.setReceiverUpi(deriveUpiHandle(receiverName));
        transaction.setAmount(normalizedAmount);
        transaction.setRemarks(request.getRemarks() != null ? request.getRemarks().trim() : "");
        transaction.setPaymentMethod(paymentMethod);
        transaction.setStatus(status);
        transaction.setTimestamp(timestamp);
        transaction.setIntegrityHash(integrityHash);
        transaction.setIdempotencyKey(effectiveIdempotencyKey);

        Transaction saved = transactionRepository.save(transaction);

        if ("SUCCESS".equals(status) && integrityHash != null) {
            persistIntegritySnapshot(saved, integrityHash);
        }

        FraudAssessment assessment = persistFraudAssessment(saved, assessmentResult, timestamp);
        boolean alertCreated = false;
        if (decision.isAlertRequired()) {
            persistFraudAlert(saved, assessmentResult, timestamp);
            alertCreated = true;
        }

        recordModelMetadataIfAvailable(ml, timestamp);

        TransactionResponse response = toResponse(saved, assessment, false);
        response.setAlertCreated(alertCreated);
        response.setTriggeredRules(assessmentResult.getRuleReport().getTriggeredRules());
        return response;
    }

    @Transactional
    public TransactionResponse confirmPendingPayment(String transactionId,
                                                     String userEmail,
                                                     PaymentVerificationRequest request) {
        Transaction tx = getAuthorizedTransactionEntity(transactionId, userEmail);
        String currentStatus = tx.getStatus() != null ? tx.getStatus().toUpperCase(Locale.ROOT) : "";

        if (!"PENDING".equals(currentStatus)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only PENDING transactions can be verified/confirmed (current status: " + tx.getStatus() + ")"
            );
        }

        FraudAssessment assessment = fraudAssessmentRepository.findByTransactionId(transactionId).orElse(null);

        if (request != null && request.isApprove()) {
            LocalDateTime committedTime = HashUtil.normalizeTimestamp(LocalDateTime.now());
            tx.setStatus("SUCCESS");
            tx.setTimestamp(committedTime);
            String hash = HashUtil.computeTransactionHash(
                    tx.getTransactionId(),
                    tx.getSender(),
                    tx.getReceiver(),
                    tx.getAmount(),
                    "SUCCESS",
                    committedTime
            );
            tx.setIntegrityHash(hash);
            Transaction saved = transactionRepository.save(tx);
            persistIntegritySnapshot(saved, hash);

            if (assessment != null) {
                String existingReason = assessment.getDecisionReason() != null ? assessment.getDecisionReason() : "";
                assessment.setDecisionReason(existingReason + " | User verification completed.");
                fraudAssessmentRepository.save(assessment);
            }
            return toResponse(saved, assessment, false);
        } else {
            tx.setStatus("FAILED");
            tx.setIntegrityHash(null);
            Transaction saved = transactionRepository.save(tx);
            if (assessment != null) {
                String existingReason = assessment.getDecisionReason() != null ? assessment.getDecisionReason() : "";
                assessment.setDecisionReason(existingReason + " | Cancelled during additional verification.");
                fraudAssessmentRepository.save(assessment);
            }
            return toResponse(saved, assessment, false);
        }
    }

    public List<TransactionResponse> getHistory(String userEmail) {
        List<Transaction> txs = transactionRepository.findByUserEmailOrderByTimestampDescIdDesc(userEmail);
        Map<String, FraudAssessment> assessmentByTxId = fraudAssessmentRepository
                .findByUserEmailOrderByCreatedAtDescIdDesc(userEmail)
                .stream()
                .collect(Collectors.toMap(
                        FraudAssessment::getTransactionId,
                        a -> a,
                        (first, second) -> first
                ));

        return txs.stream()
                .map(tx -> toResponse(tx, assessmentByTxId.get(tx.getTransactionId()), false))
                .toList();
    }

    public TransactionResponse getTransactionById(String transactionId, String userEmail) {
        Transaction transaction = getAuthorizedTransactionEntity(transactionId, userEmail);
        FraudAssessment assessment = fraudAssessmentRepository.findByTransactionId(transactionId).orElse(null);
        return toResponse(transaction, assessment, false);
    }

    public Transaction getAuthorizedTransactionEntity(String transactionId, String userEmail) {
        Transaction transaction = transactionRepository.findByTransactionId(transactionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found"));

        if (!transaction.getUserEmail().equalsIgnoreCase(userEmail)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not authorized to access this transaction"
            );
        }

        return transaction;
    }

    public TransactionResponse toResponse(Transaction transaction, FraudAssessment assessment, boolean idempotentReplay) {
        IntegrityService.IntegrityEvaluation integrityEval = integrityService.evaluateIntegrity(transaction);
        List<RuleEvaluationResult> triggeredRules = deserializeRules(assessment != null ? assessment.getTriggeredRulesJson() : null);

        TransactionResponse.TransactionResponseBuilder builder = TransactionResponse.builder()
                .transactionId(transaction.getTransactionId())
                .sender(transaction.getSender())
                .receiver(transaction.getReceiver())
                .receiverUpi(transaction.getReceiverUpi())
                .amount(transaction.getAmount())
                .remarks(transaction.getRemarks())
                .paymentMethod(transaction.getPaymentMethod())
                .status(transaction.getStatus())
                .timestamp(transaction.getTimestamp())
                .integrityHash(transaction.getIntegrityHash())
                .integrityStatus(integrityEval.getIntegrityStatus())
                .idempotentReplay(idempotentReplay)
                .triggeredRules(triggeredRules);

        if (assessment != null) {
            builder
                    .ruleScore(assessment.getRuleScore() != null ? assessment.getRuleScore().doubleValue() : null)
                    .xgboostProbability(assessment.getXgboostProbability() != null ? assessment.getXgboostProbability().doubleValue() : null)
                    .anomalyScore(assessment.getAnomalyScore() != null ? assessment.getAnomalyScore().doubleValue() : null)
                    .predictedClass(assessment.getPredictedClass())
                    .anomaly(assessment.getAnomaly())
                    .riskScore(assessment.getFinalRiskScore() != null ? assessment.getFinalRiskScore().doubleValue() : null)
                    .decision(assessment.getDecision())
                    .assessmentStatus(assessment.getAssessmentStatus())
                    .modelVersion(assessment.getModelVersion())
                    .aiExplanation(assessment.getAiExplanation())
                    .explanationFromAi("GEMINI".equalsIgnoreCase(assessment.getExplanationSource()))
                    .decisionReason(assessment.getDecisionReason())
                    .alertCreated("HOLD".equalsIgnoreCase(assessment.getDecision()) || "BLOCK".equalsIgnoreCase(assessment.getDecision()));
        }

        return builder.build();
    }

    public List<RuleEvaluationResult> deserializeRules(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private void persistIntegritySnapshot(Transaction saved, String hash) {
        if (snapshotRepository.findByTransactionId(saved.getTransactionId()).isPresent()) {
            return;
        }
        IntegritySnapshot snapshot = new IntegritySnapshot();
        snapshot.setTransactionId(saved.getTransactionId());
        snapshot.setSender(saved.getSender());
        snapshot.setReceiver(saved.getReceiver());
        snapshot.setAmount(saved.getAmount());
        snapshot.setStatus(saved.getStatus());
        snapshot.setTimestamp(saved.getTimestamp());
        snapshot.setOriginalHash(hash);
        snapshotRepository.save(snapshot);
    }

    private FraudAssessment persistFraudAssessment(Transaction saved,
                                                   RiskAssessmentResult result,
                                                   LocalDateTime timestamp) {
        AggregatedRiskResult agg = result.getAggregatedRisk();
        DecisionOutcome decision = result.getDecisionOutcome();
        MlPredictionResult ml = result.getMlPrediction();

        FraudAssessment entity = new FraudAssessment();
        entity.setTransactionId(saved.getTransactionId());
        entity.setTransaction(saved);
        entity.setUserEmail(saved.getUserEmail());
        entity.setRuleScore(toDecimal2(agg.getRuleScore()));
        entity.setXgboostProbability(agg.getXgboostProbability() != null ? toDecimal4(agg.getXgboostProbability()) : null);
        entity.setAnomalyScore(agg.getAnomalyScore() != null ? toDecimal4(agg.getAnomalyScore()) : null);
        entity.setPredictedClass(ml != null ? ml.getPredictedClass() : "UNAVAILABLE");
        entity.setAnomaly(ml != null ? ml.getAnomaly() : null);
        entity.setFinalRiskScore(toDecimal2(agg.getFinalRiskScore()));
        entity.setDecision(decision.getDecision().name());
        entity.setAssessmentStatus(agg.getAssessmentStatus().name());
        entity.setModelVersion(agg.getModelVersion());
        entity.setDecisionReason(decision.getDecisionReason());
        entity.setTriggeredRulesJson(serializeRules(result.getRuleReport().getTriggeredRules()));
        entity.setAiExplanation(result.getAiExplanation());
        entity.setExplanationSource(result.isExplanationFromAi() ? "GEMINI" : "STRUCTURED_FALLBACK");
        entity.setCreatedAt(timestamp);
        return fraudAssessmentRepository.save(entity);
    }

    private void persistFraudAlert(Transaction saved,
                                   RiskAssessmentResult result,
                                   LocalDateTime timestamp) {
        DecisionOutcome decision = result.getDecisionOutcome();
        AggregatedRiskResult agg = result.getAggregatedRisk();

        String triggeredNames = result.getRuleReport().getTriggeredRules().stream()
                .map(RuleEvaluationResult::getRuleName)
                .collect(Collectors.joining(", "));
        String detectionReason = triggeredNames.isBlank()
                ? decision.getDecisionReason()
                : "Triggered Rules: " + triggeredNames + " | " + decision.getDecisionReason();

        FraudAlert alert = new FraudAlert();
        alert.setTransactionId(saved.getTransactionId());
        alert.setTransaction(saved);
        alert.setUserEmail(saved.getUserEmail());
        alert.setAmount(saved.getAmount());
        alert.setRiskScore(toDecimal2(agg.getFinalRiskScore()));
        alert.setSeverity(decision.getAlertSeverity() != null ? decision.getAlertSeverity().name() : "HIGH");
        alert.setDetectionReason(detectionReason.length() > 1000 ? detectionReason.substring(0, 1000) : detectionReason);
        alert.setExplanation(result.getAiExplanation() != null ? result.getAiExplanation() : decision.getDecisionReason());
        alert.setReviewStatus("OPEN");
        alert.setCreatedAt(timestamp);
        fraudAlertRepository.save(alert);
    }

    private void recordModelMetadataIfAvailable(MlPredictionResult ml, LocalDateTime now) {
        if (ml == null || !ml.isAvailable()) {
            return;
        }
        String version = ml.getModelVersion() != null ? ml.getModelVersion() : "1.0";
        String status = ml.getModelStatus() != null ? ml.getModelStatus() : "TRAINED";
        try {
            upsertModelMetadata("XGBoost", version, status, now);
            upsertModelMetadata("IsolationForest", version, status, now);
        } catch (Exception ex) {
            log.debug("Could not persist model metadata snapshot: {}", ex.getMessage());
        }
    }

    private void upsertModelMetadata(String name, String version, String status, LocalDateTime now) {
        ModelMetadata meta = modelMetadataRepository.findByModelNameAndModelVersion(name, version)
                .orElseGet(ModelMetadata::new);
        meta.setModelName(name);
        meta.setModelVersion(version);
        meta.setStatus(status);
        if (meta.getTrainedAt() == null) {
            meta.setTrainedAt(now);
        }
        meta.setLastCheckedAt(now);
        modelMetadataRepository.save(meta);
    }

    private String serializeRules(List<RuleEvaluationResult> rules) {
        try {
            return objectMapper.writeValueAsString(rules != null ? rules : List.of());
        } catch (Exception ex) {
            return "[]";
        }
    }

    private String resolveIdempotencyKey(String headerKey, String bodyKey) {
        if (headerKey != null && !headerKey.isBlank()) {
            return headerKey.trim();
        }
        if (bodyKey != null && !bodyKey.isBlank()) {
            return bodyKey.trim();
        }
        return null;
    }

    private BigDecimal toDecimal2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal toDecimal4(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP);
    }

    private String generateUniqueTransactionId() {
        String candidate;
        do {
            candidate = "TX" + UUID.randomUUID().toString()
                    .replace("-", "")
                    .substring(0, 10)
                    .toUpperCase(Locale.ROOT);
        } while (transactionRepository.existsByTransactionId(candidate));
        return candidate;
    }

    private String deriveUpiHandle(String receiver) {
        if (receiver.contains("@")) {
            return receiver.toLowerCase(Locale.ROOT);
        }
        String clean = receiver.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return (clean.isEmpty() ? "merchant" : clean) + "@upi";
    }
}
