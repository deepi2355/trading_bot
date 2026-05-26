package com.tradingbot.controller;

import com.tradingbot.service.RiskEngineService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/risk")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class RiskController {

    private final RiskEngineService risk;

    @GetMapping("/summary")
    public Map<String, Object> summary() { return risk.summary(); }

    @PostMapping("/reset-circuit-breaker")
    public ResponseEntity<Map<String, Object>> resetCb() {
        risk.resetCircuitBreaker();
        return ResponseEntity.ok(Map.of("success", true, "message", "Circuit breaker reset"));
    }
}
