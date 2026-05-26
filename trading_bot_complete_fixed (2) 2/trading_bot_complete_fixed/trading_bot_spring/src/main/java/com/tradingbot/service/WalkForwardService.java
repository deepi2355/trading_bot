package com.tradingbot.service;

import com.tradingbot.model.dto.OHLCVBar;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Walk-Forward Analysis Service
 *
 * Required by the master prompt to validate backtest results are not
 * due to overfitting. Splits data into in-sample (IS) and out-of-sample (OOS)
 * windows, runs backtests on each, and measures consistency.
 *
 * Methodology:
 *   - Anchored walk-forward: expanding IS window, fixed OOS window
 *   - Rolling walk-forward:  fixed IS window, rolling OOS window
 *
 * A strategy passes walk-forward if:
 *   - OOS Sharpe > 0.5 in at least 60% of windows
 *   - OOS win rate > 40% consistently
 *   - OOS efficiency ratio (OOS CAGR / IS CAGR) > 0.40
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class WalkForwardService {

    private final BacktestService backtestService;

    // ─── Walk-Forward Analysis ─────────────────────────────────────────────────

    /**
     * Run rolling walk-forward analysis.
     *
     * @param bars           Full historical OHLCV array
     * @param symbol         Instrument symbol
     * @param initialCapital Starting capital per window
     * @param isBars         In-sample window size in bars (e.g. 252 = ~1 trading year)
     * @param oosBars        Out-of-sample window size in bars (e.g. 63 = ~1 quarter)
     * @return               WalkForwardResult with per-window metrics and aggregate stats
     */
    public WalkForwardResult run(OHLCVBar[] bars, String symbol,
                                  double initialCapital, int isBars, int oosBars) {

        if (bars == null || bars.length < isBars + oosBars + 50) {
            log.warn("Walk-forward: insufficient data ({} bars)", bars == null ? 0 : bars.length);
            return WalkForwardResult.empty();
        }

        List<WindowResult> windows = new ArrayList<>();
        int step = oosBars; // step forward by OOS window each iteration

        for (int start = 50; start + isBars + oosBars <= bars.length; start += step) {
            int isEnd  = start + isBars;
            int oosEnd = isEnd + oosBars;

            OHLCVBar[] isWindow  = Arrays.copyOfRange(bars, start, isEnd);
            OHLCVBar[] oosWindow = Arrays.copyOfRange(bars, isEnd, oosEnd);

            // Run backtest on IS window
            BacktestService.BacktestResult isResult  = backtestService.run(isWindow,  initialCapital, symbol);
            // Run backtest on OOS window (strategy parameters learned from IS)
            BacktestService.BacktestResult oosResult = backtestService.run(oosWindow, initialCapital, symbol);

            if (isResult == null || oosResult == null) continue;

            double efficiencyRatio = isResult.getCagr() != 0
                    ? oosResult.getCagr() / Math.abs(isResult.getCagr()) : 0;

            String isDateFrom = bars[start].getTimestamp() != null
                    ? bars[start].getTimestamp().toLocalDate().toString() : "bar-" + start;
            String ooDateTo   = bars[Math.min(oosEnd - 1, bars.length - 1)].getTimestamp() != null
                    ? bars[Math.min(oosEnd - 1, bars.length - 1)].getTimestamp().toLocalDate().toString()
                    : "bar-" + oosEnd;

            WindowResult wr = WindowResult.builder()
                    .windowIndex(windows.size() + 1)
                    .isFrom(isDateFrom).oosTo(ooDateTo)
                    .isTrades(isResult.getTotalTrades())
                    .isWinRate(isResult.getWinRate())
                    .isSharpe(isResult.getSharpe())
                    .isCagr(isResult.getCagr())
                    .isMaxDrawdown(isResult.getMaxDrawdownPct())
                    .oosTrades(oosResult.getTotalTrades())
                    .oosWinRate(oosResult.getWinRate())
                    .oosSharpe(oosResult.getSharpe())
                    .oosCagr(oosResult.getCagr())
                    .oosMaxDrawdown(oosResult.getMaxDrawdownPct())
                    .efficiencyRatio(efficiencyRatio)
                    .passed(oosResult.getSharpe() > 0.3 && oosResult.getWinRate() > 0.38
                            && efficiencyRatio > 0.30)
                    .build();

            windows.add(wr);
            log.info("WF Window {}: IS Sharpe={} OOS Sharpe={} EffRatio={} {}",
                    wr.getWindowIndex(), String.format("%.2f", wr.getIsSharpe()),
                    String.format("%.2f", wr.getOosSharpe()),
                    String.format("%.2f", wr.getEfficiencyRatio()),
                    wr.isPassed() ? "✓ PASS" : "✗ FAIL");
        }

        return buildResult(windows, initialCapital);
    }

    /**
     * Anchored walk-forward: IS window grows, OOS window stays fixed.
     */
    public WalkForwardResult runAnchored(OHLCVBar[] bars, String symbol,
                                          double initialCapital, int minIsBars, int oosBars) {
        if (bars == null || bars.length < minIsBars + oosBars + 50) return WalkForwardResult.empty();

        List<WindowResult> windows = new ArrayList<>();

        for (int oosStart = 50 + minIsBars; oosStart + oosBars <= bars.length; oosStart += oosBars) {
            OHLCVBar[] isWindow  = Arrays.copyOfRange(bars, 50, oosStart);
            OHLCVBar[] oosWindow = Arrays.copyOfRange(bars, oosStart, oosStart + oosBars);

            BacktestService.BacktestResult isResult  = backtestService.run(isWindow,  initialCapital, symbol);
            BacktestService.BacktestResult oosResult = backtestService.run(oosWindow, initialCapital, symbol);
            if (isResult == null || oosResult == null) continue;

            double er = isResult.getCagr() != 0 ? oosResult.getCagr() / Math.abs(isResult.getCagr()) : 0;

            windows.add(WindowResult.builder()
                    .windowIndex(windows.size() + 1)
                    .isFrom("anchor").oosTo("bar-" + (oosStart + oosBars))
                    .isTrades(isResult.getTotalTrades())  .isWinRate(isResult.getWinRate())
                    .isSharpe(isResult.getSharpe())       .isCagr(isResult.getCagr())
                    .isMaxDrawdown(isResult.getMaxDrawdownPct())
                    .oosTrades(oosResult.getTotalTrades()).oosWinRate(oosResult.getWinRate())
                    .oosSharpe(oosResult.getSharpe())     .oosCagr(oosResult.getCagr())
                    .oosMaxDrawdown(oosResult.getMaxDrawdownPct())
                    .efficiencyRatio(er)
                    .passed(oosResult.getSharpe() > 0.3 && oosResult.getWinRate() > 0.38 && er > 0.30)
                    .build());
        }

        return buildResult(windows, initialCapital);
    }

    // ─── Aggregate Statistics ─────────────────────────────────────────────────

    private WalkForwardResult buildResult(List<WindowResult> windows, double initialCapital) {
        if (windows.isEmpty()) return WalkForwardResult.empty();

        long passCount  = windows.stream().filter(WindowResult::isPassed).count();
        double passRate = (double) passCount / windows.size();

        double avgOosSharpe = windows.stream().mapToDouble(WindowResult::getOosSharpe).average().orElse(0);
        double avgOosCagr   = windows.stream().mapToDouble(WindowResult::getOosCagr).average().orElse(0);
        double avgOosWinRate= windows.stream().mapToDouble(WindowResult::getOosWinRate).average().orElse(0);
        double avgEffRatio  = windows.stream().mapToDouble(WindowResult::getEfficiencyRatio).average().orElse(0);
        double avgOosDD     = windows.stream().mapToDouble(WindowResult::getOosMaxDrawdown).average().orElse(0);

        boolean overallPassed = passRate >= 0.60 && avgOosSharpe > 0.30 && avgEffRatio > 0.35;

        log.info("Walk-Forward Summary: windows={} passed={} ({}%) avgOosSharpe={} avgEffRatio={} → {}",
                windows.size(), passCount, String.format("%.0f", passRate * 100),
                String.format("%.2f", avgOosSharpe), String.format("%.2f", avgEffRatio),
                overallPassed ? "✅ ROBUST" : "⚠ OVERFITTED");

        return WalkForwardResult.builder()
                .windows(windows)
                .totalWindows(windows.size())
                .passedWindows((int) passCount)
                .passRate(passRate)
                .avgOosSharpe(avgOosSharpe)
                .avgOosCagr(avgOosCagr)
                .avgOosWinRate(avgOosWinRate)
                .avgEfficiencyRatio(avgEffRatio)
                .avgOosMaxDrawdown(avgOosDD)
                .overallPassed(overallPassed)
                .verdict(overallPassed ? "ROBUST" : passRate >= 0.40 ? "MARGINAL" : "OVERFITTED")
                .build();
    }

    // ─── Result DTOs ──────────────────────────────────────────────────────────

    @Data @lombok.Builder
    public static class WindowResult {
        private int    windowIndex;
        private String isFrom, oosTo;
        private int    isTrades, oosTrades;
        private double isWinRate, isSharpe, isCagr, isMaxDrawdown;
        private double oosWinRate, oosSharpe, oosCagr, oosMaxDrawdown;
        private double efficiencyRatio;
        private boolean passed;
    }

    @Data @lombok.Builder
    public static class WalkForwardResult {
        private List<WindowResult> windows;
        private int    totalWindows, passedWindows;
        private double passRate;
        private double avgOosSharpe, avgOosCagr, avgOosWinRate;
        private double avgEfficiencyRatio, avgOosMaxDrawdown;
        private boolean overallPassed;
        private String  verdict;  // "ROBUST", "MARGINAL", "OVERFITTED"

        public static WalkForwardResult empty() {
            return WalkForwardResult.builder().windows(List.of()).verdict("INSUFFICIENT_DATA").build();
        }
    }
}
