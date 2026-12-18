package com.securepay.backend.service;

import com.securepay.backend.dto.PaymentRequest;
import com.securepay.backend.dto.TransactionResponse;
import com.securepay.backend.entity.IntegritySnapshot;
import com.securepay.backend.entity.Transaction;
import com.securepay.backend.entity.User;
import com.securepay.backend.repository.IntegritySnapshotRepository;
import com.securepay.backend.repository.TransactionRepository;
import com.securepay.backend.repository.UserRepository;
import com.securepay.backend.security.HashUtil;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class PaymentService {

    private final TransactionRepository transactionRepository;
    private final IntegritySnapshotRepository snapshotRepository;
    private final UserRepository userRepository;

    public PaymentService(TransactionRepository transactionRepository,
                          IntegritySnapshotRepository snapshotRepository,
                          UserRepository userRepository) {
        this.transactionRepository = transactionRepository;
        this.snapshotRepository = snapshotRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public TransactionResponse createPayment(String userEmail, PaymentRequest request) {
        User senderUser = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        String transactionId = generateUniqueTransactionId();
        String senderName = senderUser.getName() != null && !senderUser.getName().isBlank()
                ? senderUser.getName()
                : senderUser.getEmail();
        String receiverName = request.getReceiver().trim();
        BigDecimal normalizedAmount = HashUtil.normalizeAmount(request.getAmount());
        String status = "SUCCESS";
        LocalDateTime timestamp = HashUtil.normalizeTimestamp(LocalDateTime.now());

        String hash = HashUtil.computeTransactionHash(
                transactionId,
                senderName,
                receiverName,
                normalizedAmount,
                status,
                timestamp
        );

        Transaction transaction = new Transaction();
        transaction.setTransactionId(transactionId);
        transaction.setUserEmail(senderUser.getEmail());
        transaction.setSender(senderName);
        transaction.setReceiver(receiverName);
        transaction.setReceiverUpi(deriveUpiHandle(receiverName));
        transaction.setAmount(normalizedAmount);
        transaction.setRemarks(request.getRemarks() != null ? request.getRemarks().trim() : "");
        transaction.setPaymentMethod(
                request.getPaymentMethod() != null && !request.getPaymentMethod().isBlank()
                        ? request.getPaymentMethod().trim().toUpperCase(Locale.ROOT)
                        : "UPI"
        );
        transaction.setStatus(status);
        transaction.setTimestamp(timestamp);
        transaction.setIntegrityHash(hash);

        Transaction saved = transactionRepository.save(transaction);

        IntegritySnapshot snapshot = new IntegritySnapshot();
        snapshot.setTransactionId(transactionId);
        snapshot.setSender(senderName);
        snapshot.setReceiver(receiverName);
        snapshot.setAmount(normalizedAmount);
        snapshot.setStatus(status);
        snapshot.setTimestamp(timestamp);
        snapshot.setOriginalHash(hash);
        snapshotRepository.save(snapshot);

        return toResponse(saved);
    }

    public List<TransactionResponse> getHistory(String userEmail) {
        return transactionRepository.findByUserEmailOrderByTimestampDescIdDesc(userEmail)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public TransactionResponse getTransactionById(String transactionId, String userEmail) {
        Transaction transaction = getAuthorizedTransactionEntity(transactionId, userEmail);
        return toResponse(transaction);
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

    private TransactionResponse toResponse(Transaction transaction) {
        return TransactionResponse.builder()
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
                .build();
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
