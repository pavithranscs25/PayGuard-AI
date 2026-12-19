package com.securepay.backend.service;

import com.securepay.backend.dto.DashboardSummaryResponse;
import com.securepay.backend.dto.FraudAlertResponse;
import com.securepay.backend.dto.TransactionAnalysisRequest;
import com.securepay.backend.dto.TransactionDetailsResponse;
import com.securepay.backend.dto.TransactionResponse;
import com.securepay.backend.entity.FraudAlert;
import com.securepay.backend.entity.FraudAssessment;
import com.securepay.backend.entity.IntegrityAuditLog;
import com.securepay.backend.entity.Transaction;
import com.securepay.backend.fraud.MlHealthStatus;
import com.securepay.backend.fraud.RiskAssessmentResult;
import com.securepay.backend.repository.FraudAlertRepository;
import com.securepay.backend.repository.FraudAssessmentRepository;
import com.securepay.backend.repository.IntegrityAuditLogRepository;
import com.securepay.backend.repository.TransactionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Provides unified dashboard aggregation, fraud alert management, transaction lifecycle
 * inspection, and pre-transaction dry-run analysis for PayGuard AI endpoints.
 */
@Service
public class PayGuardDashboardService {

    private static final Set<String> ALLOWED_REVIEW_STATUSES = Set.of(
            "OPEN", "UNDER_REVIEW", "CONFIRMED_FRAUD", "FALSE_POSITIVE", "RESOLVED"
    );

    private final TransactionRepository transactionRepository;
    private final FraudAssessmentRepository fraudAssessmentRepository;
    private final FraudAlertRepository fraudAlertRepository;
    private final IntegrityAuditLogRepository auditLogRepository;
    private final IntegrityService integrityService;
    private final PaymentService paymentService;
    private final RiskAssessmentService riskAssessmentService;
    private final PayGuardMlClient mlClient;

    public PayGuardDashboardService(TransactionRepository transactionRepository,
                                    FraudAssessmentRepository fraudAssessmentRepository,
                                    FraudAlertRepository fraudAlertRepository,
                                    IntegrityAuditLogRepository auditLogRepository,
                                    IntegrityService integrityService,
                                    PaymentService paymentService,
                                    RiskAssessmentService riskAssessmentService,
                                    PayGuardMlClient mlClient) {
        this.transactionRepository = transactionRepository;
        this.fraudAssessmentRepository = fraudAssessmentRepository;
        this.fraudAlertRepository = fraudAlertRepository;
        this.auditLogRepository = auditLogRepository;
        this.integrityService = integrityService;
        this.paymentService = paymentService;
        this.riskAssessmentService = riskAssessmentService;
        this.mlClient = mlClient;
    }

    public DashboardSummaryResponse getDashboardSummary(String userEmail) {
        List<Transaction> txs = transactionRepository.findByUserEmailOrderByTimestampDescIdDesc(userEmail);
        List<FraudAssessment> assessments = fraudAssessmentRepository.findByUserEmailOrderByCreatedAtDescIdDesc(userEmail);
        List<FraudAlert> alerts = fraudAlertRepository.findByUserEmailOrderByCreatedAtDescIdDesc(userEmail);

        long successful = 0;
        long pending = 0;
        long blocked = 0;
        long held = 0;
        long validIntegrity = 0;
        long tamperedIntegrity = 0;
        BigDecimal totalAmountSent = BigDecimal.ZERO;

        for (Transaction tx : txs) {
            String status = tx.getStatus() != null ? tx.getStatus().toUpperCase(Locale.ROOT) : "";
            switch (status) {
                case "SUCCESS" -> {
                    successful++;
                    if (tx.getAmount() != null) {
                        totalAmountSent = totalAmountSent.add(tx.getAmount());
                    }
                }
                case "PENDING" -> pending++;
                case "BLOCKED" -> blocked++;
                case "HELD" -> held++;
                default -> { }
            }

            IntegrityService.IntegrityEvaluation eval = integrityService.evaluateIntegrity(tx);
            if (IntegrityService.STATUS_VALID.equals(eval.getIntegrityStatus())) {
                validIntegrity++;
            } else if (IntegrityService.STATUS_TAMPERED.equals(eval.getIntegrityStatus())) {
                tamperedIntegrity++;
            }
        }

        long suspicious = assessments.stream()
                .filter(a -> !"ALLOW".equalsIgnoreCase(a.getDecision()))
                .count();

        long openAlerts = alerts.stream()
                .filter(a -> "OPEN".equalsIgnoreCase(a.getReviewStatus())
                        || "UNDER_REVIEW".equalsIgnoreCase(a.getReviewStatus()))
                .count();

        MlHealthStatus mlHealth = mlClient.checkHealth();

        return DashboardSummaryResponse.builder()
                .totalTransactions(txs.size())
                .successfulTransactions(successful)
                .pendingTransactions(pending)
                .blockedTransactions(blocked)
                .heldTransactions(held)
                .suspiciousTransactions(suspicious)
                .totalFraudAlerts(alerts.size())
                .openFraudAlerts(openAlerts)
                .validIntegrityRecords(validIntegrity)
                .tamperedTransactionRecords(tamperedIntegrity)
                .totalAmountSent(totalAmountSent)
                .mlServiceReachable(mlHealth.isReachable())
                .mlServiceStatus(mlHealth.getStatus())
                .mlModelVersion(mlHealth.getModelVersion())
                .build();
    }

    public List<FraudAlertResponse> getAlerts(String userEmail) {
        return fraudAlertRepository.findByUserEmailOrderByCreatedAtDescIdDesc(userEmail)
                .stream()
                .map(this::toAlertResponse)
                .toList();
    }

    @Transactional
    public FraudAlertResponse updateAlertStatus(Long alertId, String userEmail, String reviewStatus) {
        FraudAlert alert = fraudAlertRepository.findByIdAndUserEmail(alertId, userEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Fraud alert not found"));

        String normalized = reviewStatus != null ? reviewStatus.trim().toUpperCase(Locale.ROOT) : "";
        if (!ALLOWED_REVIEW_STATUSES.contains(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported review status: " + reviewStatus);
        }

        alert.setReviewStatus(normalized);
        alert.setReviewedAt(LocalDateTime.now());
        return toAlertResponse(fraudAlertRepository.save(alert));
    }

    public TransactionDetailsResponse getTransactionLifecycle(String transactionId, String userEmail) {
        Transaction tx = paymentService.getAuthorizedTransactionEntity(transactionId, userEmail);
        FraudAssessment assessment = fraudAssessmentRepository.findByTransactionId(transactionId).orElse(null);
        IntegrityService.IntegrityEvaluation integrityEval = integrityService.evaluateIntegrity(tx);
        List<FraudAlertResponse> alerts = fraudAlertRepository
                .findByTransactionIdOrderByCreatedAtDescIdDesc(transactionId)
                .stream()
                .map(this::toAlertResponse)
                .toList();
        List<IntegrityAuditLog> auditLogs = auditLogRepository
                .findByTransactionIdOrderByVerificationTimeDescIdDesc(transactionId);

        TransactionResponse txDto = paymentService.toResponse(tx, assessment, false);

        TransactionDetailsResponse.FraudAssessmentDetail assessmentDetail = null;
        if (assessment != null) {
            assessmentDetail = TransactionDetailsResponse.FraudAssessmentDetail.builder()
                    .ruleScore(assessment.getRuleScore())
                    .xgboostProbability(assessment.getXgboostProbability())
                    .anomalyScore(assessment.getAnomalyScore())
                    .predictedClass(assessment.getPredictedClass())
                    .anomaly(assessment.getAnomaly())
                    .finalRiskScore(assessment.getFinalRiskScore())
                    .decision(assessment.getDecision())
                    .assessmentStatus(assessment.getAssessmentStatus())
                    .modelVersion(assessment.getModelVersion())
                    .decisionReason(assessment.getDecisionReason())
                    .aiExplanation(assessment.getAiExplanation())
                    .explanationSource(assessment.getExplanationSource())
                    .rules(paymentService.deserializeRules(assessment.getTriggeredRulesJson()))
                    .createdAt(assessment.getCreatedAt())
                    .build();
        }

        TransactionDetailsResponse.IntegrityDetail integrityDetail = TransactionDetailsResponse.IntegrityDetail.builder()
                .integrityStatus(integrityEval.getIntegrityStatus())
                .storedHash(tx.getIntegrityHash())
                .snapshotHash(integrityEval.getSnapshotHash())
                .currentComputedHash(integrityEval.getCurrentHash())
                .snapshotPresent(integrityEval.isSnapshotPresent())
                .changedFields(integrityEval.getChangedFields())
                .build();

        return TransactionDetailsResponse.builder()
                .transaction(txDto)
                .fraudAssessment(assessmentDetail)
                .integrity(integrityDetail)
                .alerts(alerts)
                .verificationHistory(auditLogs)
                .build();
    }

    public RiskAssessmentResult analyzeTransaction(String userEmail, TransactionAnalysisRequest request) {
        return riskAssessmentService.assessTransaction(
                userEmail,
                request.getReceiver().trim(),
                request.getAmount(),
                request.getPaymentMethod(),
                LocalDateTime.now(),
                request.getTransactionId()
        );
    }

    private FraudAlertResponse toAlertResponse(FraudAlert alert) {
        return FraudAlertResponse.builder()
                .id(alert.getId())
                .transactionId(alert.getTransactionId())
                .amount(alert.getAmount())
                .riskScore(alert.getRiskScore())
                .severity(alert.getSeverity())
                .detectionReason(alert.getDetectionReason())
                .explanation(alert.getExplanation())
                .reviewStatus(alert.getReviewStatus())
                .createdAt(alert.getCreatedAt())
                .reviewedAt(alert.getReviewedAt())
                .build();
    }
}
