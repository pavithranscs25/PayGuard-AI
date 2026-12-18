package com.securepay.backend.service;

import com.securepay.backend.entity.IntegrityAuditLog;
import com.securepay.backend.entity.IntegritySnapshot;
import com.securepay.backend.entity.Transaction;
import com.securepay.backend.repository.IntegrityAuditLogRepository;
import com.securepay.backend.repository.IntegritySnapshotRepository;
import com.securepay.backend.security.HashUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class IntegrityService {

    public static final String RESULT_NO_TAMPER = "NO TAMPER";
    public static final String RESULT_TAMPER_DETECTED = "TAMPER DETECTED";

    private final PaymentService paymentService;
    private final IntegritySnapshotRepository snapshotRepository;
    private final IntegrityAuditLogRepository auditLogRepository;

    public IntegrityService(PaymentService paymentService,
                            IntegritySnapshotRepository snapshotRepository,
                            IntegrityAuditLogRepository auditLogRepository) {
        this.paymentService = paymentService;
        this.snapshotRepository = snapshotRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public String verifyTransaction(String transactionId, String userEmail) {
        Transaction tx = paymentService.getAuthorizedTransactionEntity(transactionId, userEmail);
        IntegritySnapshot snapshot = snapshotRepository.findByTransactionId(transactionId).orElse(null);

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

        boolean intact = originalHash.equals(currentHash)
                && originalHash.equals(tx.getIntegrityHash())
                && "None".equals(changedFields);

        String result = intact ? RESULT_NO_TAMPER : RESULT_TAMPER_DETECTED;

        IntegrityAuditLog auditLog = new IntegrityAuditLog();
        auditLog.setTransactionId(tx.getTransactionId());
        auditLog.setResult(result);
        auditLog.setOriginalHash(originalHash);
        auditLog.setCurrentHash(currentHash);
        auditLog.setChangedFields(changedFields);
        auditLog.setVerificationTime(LocalDateTime.now());
        auditLogRepository.save(auditLog);

        return result;
    }

    public List<IntegrityAuditLog> getAuditLogs(String transactionId, String userEmail) {
        paymentService.getAuthorizedTransactionEntity(transactionId, userEmail);
        return auditLogRepository.findByTransactionIdOrderByVerificationTimeDescIdDesc(transactionId);
    }

    private String detectChangedFields(Transaction tx,
                                       IntegritySnapshot snapshot,
                                       String currentHash,
                                       String originalHash) {
        if (snapshot == null) {
            return currentHash.equals(originalHash)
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
}
