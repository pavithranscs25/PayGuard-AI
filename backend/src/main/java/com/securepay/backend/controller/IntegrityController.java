package com.securepay.backend.controller;

import com.securepay.backend.entity.IntegrityAuditLog;
import com.securepay.backend.service.IntegrityService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/integrity")
public class IntegrityController {

    private final IntegrityService integrityService;

    public IntegrityController(IntegrityService integrityService) {
        this.integrityService = integrityService;
    }

    @GetMapping("/verify/{transactionId}")
    public ResponseEntity<String> verifyTransaction(
            @PathVariable String transactionId,
            Authentication authentication) {
        String result = integrityService.verifyTransaction(transactionId, authentication.getName());
        return ResponseEntity.ok(result);
    }

    @GetMapping("/audit/{transactionId}")
    public List<IntegrityAuditLog> getAuditLogs(
            @PathVariable String transactionId,
            Authentication authentication) {
        return integrityService.getAuditLogs(transactionId, authentication.getName());
    }
}
