package com.tradingbot.service;

import com.tradingbot.config.TradingProperties;
import com.tradingbot.model.dto.OHLCVBar;
import com.tradingbot.model.dto.TradeSignal;
import com.tradingbot.model.enums.MarketRegime;
import com.tradingbot.model.enums.TradeDirection;
import com.tradingbot.strategy.BaseStrategy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class StrategyEngineService {

    private final List<BaseStrategy> strategies;     // auto-wired by Spring
    private final TradingProperties  props;

    private int       tradesToday = 0;
    private LocalDate tradeDate   = LocalDate.now();
    private final List<TradeSignal> dailySignals = new ArrayList<>();

    // ─── Public API ──────────────────────────────────────────────────────────

    public Optional<TradeSignal> getBestSignal(String symbol, OHLCVBar[] bars,
                                               MarketRegime regime, double vix) {
        refreshDailyCounter();

        if (tradesToday >= props.getMaxTradesPerDay()) {
            log.info("Daily trade cap reached — no new signals");
            return Optional.empty();
        }
        if (vix > 30) {
            log.warn("VIX={} — suppressing all signals (extreme volatility)", vix);
            return Optional.empty();
        }

        List<TradeSignal> candidates = getAllCandidates(symbol, bars, regime);
        if (candidates.isEmpty()) return Optional.empty();

        // Score: confidence 60% + normalised RR 40%
        TradeSignal best = candidates.stream()
                .max((a, b) -> Double.compare(score(a), score(b)))
                .orElse(null);
        if (best == null) return Optional.empty();

        // Suppress duplicate direction
        boolean dup = dailySignals.stream()
                .anyMatch(s -> s.getDirection() == best.getDirection()
                            && s.getSymbol().equals(best.getSymbol()));
        if (dup) {
            log.info("Duplicate direction suppressed for {}", symbol);
            return Optional.empty();
        }

        dailySignals.add(best);
        log.info("Best signal: {} {} via {} conf={} RR={}",
                best.getSymbol(), best.getDirection(), best.getStrategyName(),
                best.getConfidence(), best.getRiskReward());
        return Optional.of(best);
    }

    public void registerTrade() {
        refreshDailyCounter();
        tradesToday++;
        log.info("Trade registered. Today: {}/{}", tradesToday, props.getMaxTradesPerDay());
    }

    public int getTradesRemaining() {
        refreshDailyCounter();
        return Math.max(0, props.getMaxTradesPerDay() - tradesToday);
    }

    public int getTradesToday() {
        refreshDailyCounter();
        return tradesToday;
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────

    public List<TradeSignal> getAllCandidates(String symbol, OHLCVBar[] bars, MarketRegime regime) {
        double minConf = props.getRisk().getMinConfidence();
        double minRR   = props.getRisk().getMinRiskReward();
        List<TradeSignal> out = new ArrayList<>();
        for (BaseStrategy strat : strategies) {
            if (!strat.isRegimeCompatible(regime)) continue;
            try {
                strat.generateSignal(symbol, bars, regime)
                        .filter(s -> s.isValid(minConf, minRR))
                        .ifPresent(out::add);
            } catch (Exception e) {
                log.error("Strategy {} error: {}", strat.getName(), e.getMessage());
            }
        }
        return out;
    }

    private double score(TradeSignal s) {
        return s.getConfidence() * 0.6 + Math.min(s.getRiskReward() / 5.0, 1.0) * 0.4;
    }

    private void refreshDailyCounter() {
        if (!LocalDate.now().equals(tradeDate)) {
            tradesToday = 0;
            tradeDate   = LocalDate.now();
            dailySignals.clear();
            log.info("Daily trade counter reset");
        }
    }
}
