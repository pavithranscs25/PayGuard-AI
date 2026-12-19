package com.securepay.backend.repository;

import com.securepay.backend.entity.ModelMetadata;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ModelMetadataRepository extends JpaRepository<ModelMetadata, Long> {

    Optional<ModelMetadata> findByModelNameAndModelVersion(String modelName, String modelVersion);
}
