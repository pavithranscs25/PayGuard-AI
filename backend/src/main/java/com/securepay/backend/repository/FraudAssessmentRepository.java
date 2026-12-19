package com.securepay.backend.repository;

import com.securepay.backend.entity.FraudAssessment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FraudAssessmentRepository extends JpaRepository<FraudAssessment, Long> {

    Optional<FraudAssessment> findByTransactionId(String transactionId);

    List<FraudAssessment> findByUserEmailOrderByCreatedAtDescIdDesc(String userEmail);
}
