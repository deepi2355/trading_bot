package com.tradingbot.controller;

import com.tradingbot.model.entity.DailyPerformance;
import com.tradingbot.repository.DailyPerformanceRepository;
import com.tradingbot.repository.TradeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/performance")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class PerformanceController {

    private final DailyPerformanceRepository perfRepo;
    private final TradeRepository            tradeRepo;

    @GetMapping("/daily")
    public List<DailyPerformance> daily(@RequestParam(defaultValue = "30") int days) {
        return perfRepo.findTop30ByOrderByDateDesc();
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        List<DailyPerformance> all = perfRepo.findAllByOrderByDateAsc();
        if (all.isEmpty()) return Map.of("message", "No performance data yet");
        double totalPnl = all.stream().mapToDouble(DailyPerformance::getPnl).sum();
        double bestDay  = all.stream().mapToDouble(DailyPerformance::getPnl).max().orElse(0);
        double worstDay = all.stream().mapToDouble(DailyPerformance::getPnl).min().orElse(0);
        double currentValue = all.get(all.size() - 1).getPortfolioValue() != null
                ? all.get(all.size() - 1).getPortfolioValue() : 0;
        return Map.of(
                "totalTradingDays",   all.size(),
                "profitableDays",     all.stream().filter(d -> d.getPnl() > 0).count(),
                "totalPnl",           totalPnl,
                "bestDay",            bestDay,
                "worstDay",           worstDay,
                "avgDailyPnl",        totalPnl / all.size(),
                "currentPortfolioValue", currentValue
        );
    }
}
