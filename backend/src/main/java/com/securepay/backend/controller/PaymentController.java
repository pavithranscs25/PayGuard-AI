package com.securepay.backend.controller;

import com.securepay.backend.dto.PaymentRequest;
import com.securepay.backend.dto.PaymentVerificationRequest;
import com.securepay.backend.dto.TransactionResponse;
import com.securepay.backend.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/payment")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping({"", "/send"})
    public ResponseEntity<TransactionResponse> createPayment(
            Authentication authentication,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PaymentRequest request) {
        TransactionResponse response = paymentService.createPayment(
                authentication.getName(), request, idempotencyKey);
        HttpStatus status = Boolean.TRUE.equals(response.getIdempotentReplay())
                ? HttpStatus.OK
                : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }

    @PostMapping("/{transactionId}/confirm")
    public TransactionResponse confirmPendingPayment(
            @PathVariable String transactionId,
            Authentication authentication,
            @RequestBody(required = false) PaymentVerificationRequest request) {
        return paymentService.confirmPendingPayment(
                transactionId,
                authentication.getName(),
                request != null ? request : new PaymentVerificationRequest()
        );
    }

    @GetMapping("/history")
    public List<TransactionResponse> getHistory(Authentication authentication) {
        return paymentService.getHistory(authentication.getName());
    }

    @GetMapping("/{transactionId}")
    public TransactionResponse getTransaction(
            @PathVariable String transactionId,
            Authentication authentication) {
        return paymentService.getTransactionById(transactionId, authentication.getName());
    }
}
