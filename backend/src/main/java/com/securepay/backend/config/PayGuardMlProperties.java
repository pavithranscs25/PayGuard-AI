package com.securepay.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration properties for connecting to the PayGuard Python FastAPI ML microservice.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "payguard.ml")
public class PayGuardMlProperties {

    private String baseUrl = "http://localhost:8000";
    private int connectTimeoutMs = 2000;
    private int readTimeoutMs = 5000;
    private boolean enabled = true;
}
