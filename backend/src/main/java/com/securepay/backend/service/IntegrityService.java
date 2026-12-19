package com.securepay.backend.service;

import com.securepay.backend.entity.IntegrityAuditLog;
import com.securepay.backend.entity.IntegritySnapshot;
import com.securepay.backend.entity.Transaction;
import com.securepay.backend.repository.IntegrityAuditLogRepository;
import com.securepay.backend.repository.IntegritySnapshotRepository;
import com.securepay.backend.repository.TransactionRepository;
import com.securepay.backend.security.HashUtil;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class IntegrityService {

    public static final String RESULT_NO_TAMPER = "NO TAMPER";
    public static final String RESULT_TAMPER_DETECTED = "TAMPER DETECTED";
    public static final String STATUS_VALID = "VALID";
    public static final String STATUS_TAMPERED = "TAMPERED";
    public static final String STATUS_NOT_APPLICABLE = "NOT_APPLICABLE";

    private final TransactionRepository transactionRepository;
    private final IntegritySnapshotRepository snapshotRepository;
    private final IntegrityAuditLogRepository auditLogRepository;

    public IntegrityService(TransactionRepository transactionRepository,
                            IntegritySnapshotRepository snapshotRepository,
                            IntegrityAuditLogRepository auditLogRepository) {
        this.transactionRepository = transactionRepository;
        this.snapshotRepository = snapshotRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public String verifyTransaction(String transactionId, String userEmail) {
        Transaction tx = getAuthorizedTransaction(transactionId, userEmail);
        IntegrityEvaluation evaluation = evaluateIntegrity(tx);

        if (STATUS_NOT_APPLICABLE.equals(evaluation.getIntegrityStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Integrity verification applies only to completed SUCCESS transactions (current status: " + tx.getStatus() + ")"
            );
        }

        String result = STATUS_VALID.equals(evaluation.getIntegrityStatus())
                ? RESULT_NO_TAMPER
                : RESULT_TAMPER_DETECTED;

        IntegrityAuditLog auditLog = new IntegrityAuditLog();
        auditLog.setTransactionId(tx.getTransactionId());
        auditLog.setResult(result);
        auditLog.setOriginalHash(evaluation.getOriginalHash() != null ? evaluation.getOriginalHash() : "");
        auditLog.setCurrentHash(evaluation.getCurrentHash() != null ? evaluation.getCurrentHash() : "");
        auditLog.setChangedFields(evaluation.getChangedFields());
        auditLog.setVerificationTime(LocalDateTime.now());
        auditLogRepository.save(auditLog);

        return result;
    }

    public IntegrityEvaluation evaluateIntegrity(Transaction tx) {
        IntegritySnapshot snapshot = snapshotRepository.findByTransactionId(tx.getTransactionId()).orElse(null);

        if (snapshot == null && (tx.getIntegrityHash() == null || tx.getIntegrityHash().isBlank())) {
            return new IntegrityEvaluation(
                    STATUS_NOT_APPLICABLE,
                    null,
                    null,
                    null,
                    false,
                    "Transaction has not reached completed SUCCESS state"
            );
        }

        String currentHash = HashUtil.computeTransactionHash(
                tx.getTransactionId(),
                tx.getSender(),
                tx.getReceiver(),
                tx.getAmount(),
                tx.getStatus(),
                tx.getTimestamp()
        );

        String originalHash = snapshot != null ? snapshot.getOriginalHash() : tx.getIntegrityHash();
        String changedFields = detectChangedFields(tx, snapshot, currentHash, originalHash);

        boolean intact = originalHash != null
                && originalHash.equals(currentHash)
                && Objects.equals(originalHash, tx.getIntegrityHash())
                && "None".equals(changedFields);

        return new IntegrityEvaluation(
                intact ? STATUS_VALID : STATUS_TAMPERED,
                originalHash,
                snapshot != null ? snapshot.getOriginalHash() : null,
                currentHash,
                snapshot != null,
                changedFields
        );
    }

    public List<IntegrityAuditLog> getAuditLogs(String transactionId, String userEmail) {
        getAuthorizedTransaction(transactionId, userEmail);
        return auditLogRepository.findByTransactionIdOrderByVerificationTimeDescIdDesc(transactionId);
    }

    private Transaction getAuthorizedTransaction(String transactionId, String userEmail) {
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

    private String detectChangedFields(Transaction tx,
                                       IntegritySnapshot snapshot,
                                       String currentHash,
                                       String originalHash) {
        if (snapshot == null) {
            return Objects.equals(currentHash, originalHash)
                    ? "None"
                    : "Transaction payload does not match stored integrity hash";
        }

        List<String> diffs = new ArrayList<>();

        if (!Objects.equals(snapshot.getSender(), tx.getSender())) {
            diffs.add("sender: " + snapshot.getSender() + " -> " + tx.getSender());
        }
        if (!Objects.equals(snapshot.getReceiver(), tx.getReceiver())) {
            diffs.add("receiver: " + snapshot.getReceiver() + " -> " + tx.getReceiver());
        }

        String origAmount = HashUtil.normalizeAmount(snapshot.getAmount()).toPlainString();
        String currAmount = HashUtil.normalizeAmount(tx.getAmount()).toPlainString();
        if (!origAmount.equals(currAmount)) {
            diffs.add("amount: " + origAmount + " -> " + currAmount);
        }

        if (!Objects.equals(snapshot.getStatus(), tx.getStatus())) {
            diffs.add("status: " + snapshot.getStatus() + " -> " + tx.getStatus());
        }

        String origTime = HashUtil.formatTimestamp(snapshot.getTimestamp());
        String currTime = HashUtil.formatTimestamp(tx.getTimestamp());
        if (!origTime.equals(currTime)) {
            diffs.add("timestamp: " + origTime + " -> " + currTime);
        }

        if (!Objects.equals(snapshot.getOriginalHash(), tx.getIntegrityHash())) {
            diffs.add("integrityHash: " + snapshot.getOriginalHash() + " -> " + tx.getIntegrityHash());
        }

        return diffs.isEmpty() ? "None" : String.join("\n", diffs);
    }

    @Data
    @AllArgsConstructor
    public static class IntegrityEvaluation {
        private final String integrityStatus;
        private final String originalHash;
        private final String snapshotHash;
        private final String currentHash;
        private final boolean snapshotPresent;
        private final String changedFields;
    }
}
