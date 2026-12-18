package com.securepay.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionResponse {

    private String transactionId;
    private String sender;
    private String receiver;
    private String receiverUpi;
    private BigDecimal amount;
    private String remarks;
    private String paymentMethod;
    private String status;
    private LocalDateTime timestamp;
    private String integrityHash;
}
