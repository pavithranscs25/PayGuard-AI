package com.securepay.backend.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "integrity_audit_logs")
public class IntegrityAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transaction_id", nullable = false, length = 32)
    private String transactionId;

    @Column(nullable = false, length = 32)
    private String result;

    @Column(name = "original_hash", nullable = false, length = 64)
    private String originalHash;

    @Column(name = "current_hash", nullable = false, length = 64)
    private String currentHash;

    @Column(name = "changed_fields", nullable = false, length = 1000)
    private String changedFields;

    @Column(name = "verification_time", nullable = false)
    private LocalDateTime verificationTime;
}
