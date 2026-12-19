package com.securepay.backend.repository;

import com.securepay.backend.entity.FraudAlert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FraudAlertRepository extends JpaRepository<FraudAlert, Long> {

    List<FraudAlert> findByUserEmailOrderByCreatedAtDescIdDesc(String userEmail);

    Optional<FraudAlert> findByIdAndUserEmail(Long id, String userEmail);

    List<FraudAlert> findByTransactionIdOrderByCreatedAtDescIdDesc(String transactionId);
}
