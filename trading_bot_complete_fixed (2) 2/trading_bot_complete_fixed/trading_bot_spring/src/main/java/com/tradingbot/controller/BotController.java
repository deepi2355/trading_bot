package com.tradingbot.controller;

import com.tradingbot.config.TradingProperties;
import com.tradingbot.scheduler.TradingScheduler;
import com.tradingbot.service.MarketDataService;
import com.tradingbot.service.RiskEngineService;
import com.tradingbot.service.StrategyEngineService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/bot")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class BotController {

    private final TradingScheduler      scheduler;
    private final MarketDataService     marketData;
    private final RiskEngineService     risk;
    private final StrategyEngineService strategies;
    private final TradingProperties     props;

    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> m = new HashMap<>();
        m.put("running",      scheduler.isRunning());
        m.put("mode",         props.isPaperMode() ? "paper" : "live");
        m.put("broker",       props.getActiveBroker());
        m.put("started_at",   null);
        m.put("trades_today", strategies.getTradesToday());
        m.put("last_signal",  null);
        return m;
    }

    @PostMapping("/pause")
    public ResponseEntity<Map<String, Object>> pause() {
        scheduler.pause();
        return ResponseEntity.ok(Map.of("success", true, "status", "paused"));
    }

    @PostMapping("/resume")
    public ResponseEntity<Map<String, Object>> resume() {
        scheduler.resume();
        return ResponseEntity.ok(Map.of("success", true, "status", "running"));
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status",       "UP",
                "marketOpen",   marketData.isMarketOpen(),
                "botRunning",   scheduler.isRunning(),
                "circuitBreaker", risk.isCircuitBreakerActive()
        );
    }
}
