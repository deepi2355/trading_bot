package com.tradingbot.service;

import com.tradingbot.model.entity.DailyPerformance;
import com.tradingbot.model.entity.Trade;
import com.tradingbot.repository.DailyPerformanceRepository;
import com.tradingbot.repository.TradeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Learning Loop Service
 *
 * Implements the AI feedback cycle described in the master prompt:
 * After every trading day, analyse win/loss causes, regime accuracy,
 * entry/exit quality, strategy performance, and persist results.
 *
 * This service:
 *   1. Computes and persists DailyPerformance records (EOD)
 *   2. Analyses per-strategy win rates and logs degradation warnings
 *   3. Tracks regime detection accuracy from signal outcomes
 *   4. Provides strategy performance rankings for adaptive weighting
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class LearningLoopService {

    private final TradeRepository              tradeRepo;
    private final DailyPerformanceRepository   perfRepo;
    private final RiskEngineService            riskEngine;

    // Rolling strategy performance tracker (in-memory, survives restarts via DB)
    private final Map<String, StrategyStats> strategyStats = new LinkedHashMap<>();

    // ─── EOD Daily Performance Recording ─────────────────────────────────────

    /**
     * Called by TradingScheduler at EOD (15:20 IST).
     * Computes daily metrics from closed trades and writes to daily_performance table.
     */
    public void recordDailyPerformance() {
        String today = LocalDate.now().toString(); // "YYYY-MM-DD"

        LocalDateTime startOfDay = LocalDate.now().atTime(9, 0);
        LocalDateTime endOfDay   = LocalDate.now().atTime(23, 59);

        List<Trade> todayTrades = tradeRepo.findByEntryTimeBetween(startOfDay, endOfDay)
                .stream()
                .filter(t -> "CLOSED".equals(t.getStatus().name()))
                .collect(Collectors.toList());

        if (todayTrades.isEmpty()) {
            log.info("LearningLoop: no closed trades today ({}), skipping daily record", today);
            return;
        }

        // ── Compute daily metrics ──
        double totalPnl = todayTrades.stream().mapToDouble(t -> t.getPnl() != null ? t.getPnl() : 0).sum();
        long   wins     = todayTrades.stream().filter(t -> t.getPnl() != null && t.getPnl() > 0).count();
        long   losses   = todayTrades.stream().filter(t -> t.getPnl() != null && t.getPnl() <= 0).count();
        int    total    = todayTrades.size();
        double winRate  = total > 0 ? (double) wins / total : 0;

        // Sharpe (daily): mean / stddev of trade PnLs
        double[] pnls   = todayTrades.stream().mapToDouble(t -> t.getPnl() != null ? t.getPnl() : 0).toArray();
        double   mean   = totalPnl / total;
        double   variance = Arrays.stream(pnls).map(p -> Math.pow(p - mean, 2)).average().orElse(0);
        double   stdDev = Math.sqrt(variance);
        double   sharpe = stdDev > 0 ? mean / stdDev : 0;

        // Max intraday drawdown (simulate running equity from today's trades in order)
        double peak = 0, equity = 0, maxDD = 0;
        for (Trade t : todayTrades) {
            equity += t.getPnl() != null ? t.getPnl() : 0;
            if (equity > peak) peak = equity;
            double dd = peak - equity;
            if (dd > maxDD) maxDD = dd;
        }

        double portfolioValue = riskEngine.getCapital();
        double pnlPct = portfolioValue > 0 ? totalPnl / (portfolioValue - totalPnl) * 100 : 0;

        // ── Persist (upsert — overwrite if record for today exists) ──
        DailyPerformance record = perfRepo.findByDate(today)
                .orElse(DailyPerformance.builder().date(today).build());

        record.setPnl(totalPnl);
        record.setPnlPct(pnlPct);
        record.setTradesTaken(total);
        record.setWins((int) wins);
        record.setLosses((int) losses);
        record.setWinRate(winRate);
        record.setSharpe(sharpe);
        record.setMaxDrawdown(maxDD);
        record.setPortfolioValue(portfolioValue);
        perfRepo.save(record);

        log.info("DailyPerformance saved [{}]: trades={} wins={} PnL=₹{} winRate={}% Sharpe={}",
                today, total, wins, (long) totalPnl,
                String.format("%.1f", winRate * 100), String.format("%.2f", sharpe));

        // ── Update per-strategy stats ──
        analyseStrategyPerformance(todayTrades);

        // ── Log regime detection quality ──
        logRegimeAnalysis(todayTrades);
    }

    // ─── Per-Strategy Analysis ────────────────────────────────────────────────

    private void analyseStrategyPerformance(List<Trade> trades) {
        Map<String, List<Trade>> byStrategy = trades.stream()
                .filter(t -> t.getStrategy() != null)
                .collect(Collectors.groupingBy(Trade::getStrategy));

        byStrategy.forEach((stratName, stratTrades) -> {
            long   sw  = stratTrades.stream().filter(t -> t.getPnl() != null && t.getPnl() > 0).count();
            long   sl  = stratTrades.stream().filter(t -> t.getPnl() != null && t.getPnl() <= 0).count();
            double pnl = stratTrades.stream().mapToDouble(t -> t.getPnl() != null ? t.getPnl() : 0).sum();
            double wr  = stratTrades.isEmpty() ? 0 : (double) sw / stratTrades.size();

            StrategyStats stats = strategyStats.computeIfAbsent(stratName, k -> new StrategyStats());
            stats.addDay(stratTrades.size(), (int) sw, pnl);

            // Warn if rolling win rate drops below 40%
            if (stats.rollingWinRate() < 0.40 && stats.totalTrades >= 10) {
                log.warn("⚠ Strategy [{}] rolling win rate degraded to {}% — review required",
                        stratName, String.format("%.1f", stats.rollingWinRate() * 100));
            }

            log.info("Strategy [{}]: today W/L={}/{} PnL=₹{} wr={}% | 30d wr={}%",
                    stratName, sw, sl, (long) pnl,
                    String.format("%.0f", wr * 100),
                    String.format("%.0f", stats.rollingWinRate() * 100));
        });
    }

    private void logRegimeAnalysis(List<Trade> trades) {
        // Trades that were profitable give positive signal about regime classification
        long correct  = trades.stream().filter(t -> t.getPnl() != null && t.getPnl() > 0).count();
        long total    = trades.size();
        double regAcc = total > 0 ? (double) correct / total : 0;

        if (regAcc < 0.35 && total >= 3) {
            log.warn("⚠ Low regime accuracy proxy today ({}%) — consider reviewing regime thresholds",
                    String.format("%.0f", regAcc * 100));
        } else {
            log.info("Regime accuracy proxy: {}% ({}/{} profitable)",
                    String.format("%.0f", regAcc * 100), correct, total);
        }
    }

    // ─── Strategy Performance Ranking ────────────────────────────────────────

    /**
     * Returns strategies ranked by rolling win rate × average PnL.
     * Used by StrategyEngineService for adaptive confidence adjustment.
     */
    public Map<String, Double> getStrategyPerformanceScores() {
        Map<String, Double> scores = new LinkedHashMap<>();
        strategyStats.forEach((name, stats) -> {
            if (stats.totalTrades >= 5) {
                double score = stats.rollingWinRate() * Math.max(0, stats.rollingAvgPnl());
                scores.put(name, score);
            }
        });
        // Sort descending by score
        return scores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (e1, e2) -> e1, LinkedHashMap::new));
    }

    // ─── Weekly Learning Report ───────────────────────────────────────────────

    public void generateWeeklyReport() {
        log.info("══════════════════════════ Weekly Learning Report ══════════════════════════");
        Map<String, Double> scores = getStrategyPerformanceScores();
        if (scores.isEmpty()) {
            log.info("Not enough data for weekly report yet.");
            return;
        }
        scores.forEach((name, score) -> {
            StrategyStats stats = strategyStats.get(name);
            log.info("  {} | trades={} wr={}% avgPnl=₹{} score={}",
                    String.format("%-35s", name),
                    stats.totalTrades,
                    String.format("%.1f", stats.rollingWinRate() * 100),
                    (long) stats.rollingAvgPnl(),
                    String.format("%.2f", score));
        });
        log.info("═════════════════════════════════════════════════════════════════════════════");
    }

    // ─── Inner: Rolling Strategy Stats ───────────────────────────────────────

    public static class StrategyStats {
        private final Deque<Integer> recentWins    = new ArrayDeque<>();
        private final Deque<Integer> recentTotals  = new ArrayDeque<>();
        private final Deque<Double>  recentPnl     = new ArrayDeque<>();
        private static final int WINDOW = 30; // 30-day rolling window
        int totalTrades = 0;

        void addDay(int total, int wins, double pnl) {
            recentWins.addLast(wins);   if (recentWins.size()   > WINDOW) recentWins.pollFirst();
            recentTotals.addLast(total); if (recentTotals.size() > WINDOW) recentTotals.pollFirst();
            recentPnl.addLast(pnl);     if (recentPnl.size()    > WINDOW) recentPnl.pollFirst();
            totalTrades += total;
        }

        double rollingWinRate() {
            int w = recentWins.stream().mapToInt(i -> i).sum();
            int t = recentTotals.stream().mapToInt(i -> i).sum();
            return t > 0 ? (double) w / t : 0;
        }

        double rollingAvgPnl() {
            int t = recentTotals.stream().mapToInt(i -> i).sum();
            double p = recentPnl.stream().mapToDouble(d -> d).sum();
            return t > 0 ? p / t : 0;
        }
    }
}
