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
@Table(
        name = "model_metadata",
        indexes = {
                @Index(name = "idx_mm_name_version", columnList = "model_name,model_version")
        }
)
public class ModelMetadata {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "model_name", nullable = false, length = 64)
    private String modelName;

    @Column(name = "model_version", nullable = false, length = 64)
    private String modelVersion;

    @Column(name = "trained_at")
    private LocalDateTime trainedAt;

    @Column(nullable = false, length = 64)
    private String status;

    @Column(name = "training_dataset", length = 255)
    private String trainingDataset;

    @Column(name = "last_checked_at", nullable = false)
    private LocalDateTime lastCheckedAt;
}
