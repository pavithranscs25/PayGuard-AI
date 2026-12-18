package com.securepay.backend.security;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * Computes canonical SHA-256 hashes for transaction integrity verification.
 */
public final class HashUtil {

    private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private HashUtil() {
    }

    public static BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    public static LocalDateTime normalizeTimestamp(LocalDateTime timestamp) {
        if (timestamp == null) {
            return null;
        }
        return timestamp.truncatedTo(ChronoUnit.SECONDS);
    }

    public static String formatTimestamp(LocalDateTime timestamp) {
        LocalDateTime normalized = normalizeTimestamp(timestamp);
        return normalized == null ? "" : normalized.format(TIMESTAMP_FORMATTER);
    }

    public static String computeTransactionHash(
            String transactionId,
            String sender,
            String receiver,
            BigDecimal amount,
            String status,
            LocalDateTime timestamp) {

        String payload = String.join("|",
                nullSafe(transactionId),
                nullSafe(sender),
                nullSafe(receiver),
                normalizeAmount(amount).toPlainString(),
                nullSafe(status),
                formatTimestamp(timestamp)
        );

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hashBytes.length * 2);
            for (byte b : hashBytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", e);
        }
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
