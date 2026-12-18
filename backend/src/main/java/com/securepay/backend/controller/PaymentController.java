package com.securepay.backend.controller;

import com.securepay.backend.dto.PaymentRequest;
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

    @PostMapping
    public ResponseEntity<TransactionResponse> createPayment(
            Authentication authentication,
            @Valid @RequestBody PaymentRequest request) {
        TransactionResponse response = paymentService.createPayment(authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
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
