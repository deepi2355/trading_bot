package com.tradingbot.controller;

import com.tradingbot.model.entity.RegimeLog;
import com.tradingbot.repository.RegimeLogRepository;
import com.tradingbot.service.MarketDataService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/market")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class MarketController {

    private final MarketDataService   marketData;
    private final RegimeLogRepository regimeLogRepo;

    @GetMapping("/snapshot")
    public ResponseEntity<Map<String, Object>> snapshot() {
        Map<String, Object> result = new HashMap<>();
        result.put("nifty",       marketData.getSnapshot("NIFTY").orElse(null));
        result.put("sensex",      marketData.getSnapshot("SENSEX").orElse(null));
        result.put("global",      marketData.getGlobalContext());
        result.put("vix_regime",  marketData.getVixRegime());
        result.put("market_open", marketData.isMarketOpen());
        return ResponseEntity.ok(result);
    }

    @GetMapping("/regime")
    public ResponseEntity<?> latestRegime() {
        return regimeLogRepo.findTopByOrderByCreatedAtDesc()
                .map(r -> ResponseEntity.ok(Map.of(
                        "regime",         r.getRegime(),
                        "confidence",     r.getConfidence(),
                        "vix",            r.getVix(),
                        "trend_strength", r.getTrendStrength(),
                        "timestamp",      r.getCreatedAt())))
                .orElse(ResponseEntity.ok(Map.of("regime", "UNKNOWN", "confidence", 0)));
    }
}
