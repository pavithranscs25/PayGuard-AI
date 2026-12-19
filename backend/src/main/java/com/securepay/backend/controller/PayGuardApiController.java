package com.securepay.backend.controller;

import com.securepay.backend.config.PayGuardRiskProperties;
import com.securepay.backend.dto.DashboardSummaryResponse;
import com.securepay.backend.dto.FraudAlertResponse;
import com.securepay.backend.dto.TransactionAnalysisRequest;
import com.securepay.backend.dto.TransactionDetailsResponse;
import com.securepay.backend.fraud.MlHealthStatus;
import com.securepay.backend.fraud.RiskAssessmentResult;
import com.securepay.backend.repository.ModelMetadataRepository;
import com.securepay.backend.service.PayGuardDashboardService;
import com.securepay.backend.service.PayGuardMlClient;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class PayGuardApiController {

    private final PayGuardDashboardService dashboardService;
    private final PayGuardMlClient mlClient;
    private final PayGuardRiskProperties riskProperties;
    private final ModelMetadataRepository modelMetadataRepository;

    public PayGuardApiController(PayGuardDashboardService dashboardService,
                                 PayGuardMlClient mlClient,
                                 PayGuardRiskProperties riskProperties,
                                 ModelMetadataRepository modelMetadataRepository) {
        this.dashboardService = dashboardService;
        this.mlClient = mlClient;
        this.riskProperties = riskProperties;
        this.modelMetadataRepository = modelMetadataRepository;
    }

    @PostMapping("/transactions/analyze")
    public RiskAssessmentResult analyzeTransaction(
            Authentication authentication,
            @Valid @RequestBody TransactionAnalysisRequest request) {
        return dashboardService.analyzeTransaction(authentication.getName(), request);
    }

    @GetMapping("/transactions/{id}")
    public TransactionDetailsResponse getTransactionLifecycle(
            @PathVariable String id,
            Authentication authentication) {
        return dashboardService.getTransactionLifecycle(id, authentication.getName());
    }

    @GetMapping("/alerts")
    public List<FraudAlertResponse> getAlerts(Authentication authentication) {
        return dashboardService.getAlerts(authentication.getName());
    }

    @PutMapping("/alerts/{alertId}/review")
    public FraudAlertResponse reviewAlert(
            @PathVariable Long alertId,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        return dashboardService.updateAlertStatus(
                alertId, authentication.getName(), body.get("reviewStatus"));
    }

    @GetMapping("/dashboard/summary")
    public DashboardSummaryResponse getDashboardSummary(Authentication authentication) {
        return dashboardService.getDashboardSummary(authentication.getName());
    }

    @GetMapping("/fraud/health")
    public Map<String, Object> getFraudHealth() {
        MlHealthStatus mlHealth = mlClient.checkHealth();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("backendStatus", "UP");
        res.put("ruleEngineStatus", "ACTIVE");
        res.put("mlService", mlHealth);
        res.put("weights", Map.of(
                "ruleWeight", riskProperties.getRuleWeight(),
                "xgboostWeight", riskProperties.getXgboostWeight(),
                "isolationForestWeight", riskProperties.getIsolationForestWeight()
        ));
        res.put("thresholds", Map.of(
                "allowMax", riskProperties.getAllowMaxScore(),
                "verifyMax", riskProperties.getVerifyMaxScore(),
                "holdMax", riskProperties.getHoldMaxScore(),
                "highRiskPolicy", riskProperties.getHighRiskPolicy()
        ));
        res.put("recordedModels", modelMetadataRepository.findAll());
        return res;
    }
}
