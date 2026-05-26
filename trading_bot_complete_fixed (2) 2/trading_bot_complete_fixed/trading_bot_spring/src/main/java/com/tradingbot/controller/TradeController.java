package com.tradingbot.controller;

import com.tradingbot.model.entity.Trade;
import com.tradingbot.repository.TradeRepository;
import com.tradingbot.service.ExecutionEngineService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/trades")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class TradeController {

    private final TradeRepository        tradeRepo;
    private final ExecutionEngineService execution;

    @GetMapping
    public List<Trade> getTrades(@RequestParam(defaultValue = "50") int limit) {
        return tradeRepo.findTop50ByOrderByCreatedAtDesc();
    }

    @GetMapping("/open")
    public List<Trade> getOpenTrades() {
        return tradeRepo.findOpenTrades();
    }

    @PostMapping("/{id}/close")
    public ResponseEntity<Map<String, Object>> closeTrade(@PathVariable String id) {
        boolean ok = execution.closeTrade(id, "manual", null);
        if (!ok) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(Map.of("success", true, "tradeId", id));
    }
}
