package com.securepay.backend.repository;

import com.securepay.backend.entity.IntegrityAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IntegrityAuditLogRepository extends JpaRepository<IntegrityAuditLog, Long> {

    List<IntegrityAuditLog> findByTransactionIdOrderByVerificationTimeDescIdDesc(String transactionId);
}
