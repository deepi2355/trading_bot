package com.tradingbot.controller;

import com.tradingbot.model.dto.OHLCVBar;
import com.tradingbot.service.BacktestService;
import com.tradingbot.service.MarketDataService;
import com.tradingbot.service.MonteCarloService;
import com.tradingbot.service.WalkForwardService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/backtest")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class BacktestController {

    private static final Logger log = LoggerFactory.getLogger(BacktestController.class);

    private final BacktestService backtest;
    private final MarketDataService marketData;
    private final MonteCarloService monteCarlo;
    private final WalkForwardService walkForward;

    // ✅ Safe rounding (handles NaN/Infinity)
    private double round(double value, double factor) {
        if (!Double.isFinite(value)) return 0.0;
        return Math.round(value * factor) / factor;
    }

    // ───────────────── RUN BACKTEST ─────────────────
    @PostMapping("/run")
    public ResponseEntity<?> run(@RequestBody Map<String, Object> body) {

        try {
            log.info("✅ BACKTEST API HIT");

            String symbol = (String) body.getOrDefault("symbol", "NIFTY");
            String period = (String) body.getOrDefault("period", "2y");
            double capital = ((Number) body.getOrDefault("capital", 1_000_000)).doubleValue();

            // ✅ FETCH DATA
            OHLCVBar[] bars = marketData.getHistoricalBars(symbol, period, "1d");

            log.info("Bars fetched = {}", (bars == null ? "NULL" : bars.length));

            if (bars == null || bars.length == 0) {
                Map<String, Object> error = new HashMap<>();
                error.put("error", "No market data found");
                return ResponseEntity.badRequest().body(error);
            }

            // ✅ RUN BACKTEST
            BacktestService.BacktestResult result;
            try {
                result = backtest.run(bars, capital, symbol);
            } catch (Exception e) {
                log.error("❌ Backtest execution failed", e);

                Map<String, Object> error = new HashMap<>();
                error.put("error", "Backtest failed: " + e.getMessage());
                return ResponseEntity.internalServerError().body(error);
            }

            if (result == null) {
                Map<String, Object> error = new HashMap<>();
                error.put("error", "Backtest returned null result");
                return ResponseEntity.internalServerError().body(error);
            }

            // ✅ SAFE DATA
            List<Double> equity = result.getEquityCurve();
            if (equity == null) equity = List.of();

            List<Double> finalEquity = equity.stream()
                    .skip(Math.max(0, equity.size() - 200))
                    .toList();

            // ✅ RESPONSE MAP (FIXED TYPE ISSUE)
            Map<String, Object> response = new LinkedHashMap<>();

            response.put("total_trades", result.getTotalTrades());
            response.put("win_rate", round(result.getWinRate(), 10000));
            response.put("total_pnl", (double) Math.round(result.getTotalPnl()));
            response.put("cagr", round(result.getCagr(), 100));
            response.put("sharpe", round(result.getSharpe(), 1000));
            response.put("sortino", round(result.getSortino(), 1000));
            response.put("calmar", round(result.getCalmar(), 1000));
            response.put("max_drawdown_pct", round(result.getMaxDrawdownPct(), 100));
            response.put("profit_factor", round(result.getProfitFactor(), 1000));
            response.put("expectancy", (double) Math.round(result.getExpectancy()));
            response.put("risk_of_ruin", round(result.getRiskOfRuin(), 10000));
            response.put("equity_curve", finalEquity);
            response.put("monthly_returns",
                    result.getMonthlyReturns() == null ? Map.of() : result.getMonthlyReturns());

            log.info("✅ BACKTEST COMPLETED SUCCESSFULLY");

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("❌ Controller crash", e);

            Map<String, Object> error = new HashMap<>();
            error.put("error", "Controller error: " + e.getMessage());

            return ResponseEntity.internalServerError().body(error);
        }
    }

    // ───────────────── WALK FORWARD ─────────────────
    @PostMapping("/walk-forward")
    public ResponseEntity<?> walkForwardAnalysis(@RequestBody Map<String, Object> body) {

        try {
            String symbol = (String) body.getOrDefault("symbol", "NIFTY");
            String period = (String) body.getOrDefault("period", "3y");
            double capital = ((Number) body.getOrDefault("capital", 1_000_000)).doubleValue();
            int isBars = ((Number) body.getOrDefault("is_bars", 252)).intValue();
            int oosBars = ((Number) body.getOrDefault("oos_bars", 63)).intValue();

            OHLCVBar[] bars = marketData.getHistoricalBars(symbol, period, "1d");

            if (bars == null || bars.length == 0) {
                Map<String, Object> error = new HashMap<>();
                error.put("error", "No market data");
                return ResponseEntity.badRequest().body(error);
            }

            WalkForwardService.WalkForwardResult result =
                    walkForward.run(bars, symbol, capital, isBars, oosBars);

            List<Map<String, Object>> windowsJson = result.getWindows().stream()
                    .map(w -> {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("window", w.getWindowIndex());
                        m.put("is_sharpe", round(w.getIsSharpe(), 100));
                        m.put("oos_sharpe", round(w.getOosSharpe(), 100));
                        m.put("passed", w.isPassed());
                        return m;
                    }).toList();

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("total_windows", result.getTotalWindows());
            response.put("pass_rate", round(result.getPassRate(), 10));
            response.put("windows", windowsJson);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Walk forward failed", e);

            Map<String, Object> error = new HashMap<>();
            error.put("error", e.getMessage());

            return ResponseEntity.internalServerError().body(error);
        }
    }

    // ───────────────── MONTE CARLO ─────────────────
    @PostMapping("/monte-carlo")
    public ResponseEntity<?> monteCarloSimulation(@RequestBody Map<String, Object> body) {

        try {
            String symbol = (String) body.getOrDefault("symbol", "NIFTY");
            String period = (String) body.getOrDefault("period", "2y");
            double capital = ((Number) body.getOrDefault("capital", 1_000_000)).doubleValue();
            int sims = ((Number) body.getOrDefault("simulations", 1000)).intValue();
            double ruin = ((Number) body.getOrDefault("ruin_threshold", 0.5)).doubleValue();

            OHLCVBar[] bars = marketData.getHistoricalBars(symbol, period, "1d");

            if (bars == null || bars.length == 0) {
                Map<String, Object> error = new HashMap<>();
                error.put("error", "No market data");
                return ResponseEntity.badRequest().body(error);
            }

            BacktestService.BacktestResult bt = backtest.run(bars, capital, symbol);

            if (bt == null || bt.getTotalTrades() < 5) {
                Map<String, Object> error = new HashMap<>();
                error.put("error", "Not enough trades");
                return ResponseEntity.badRequest().body(error);
            }

            List<Double> eq = bt.getEquityCurve();
            if (eq == null) eq = List.of();

            List<Double> tradePnls = new ArrayList<>();
            for (int i = 1; i < eq.size(); i++) {
                double delta = eq.get(i) - eq.get(i - 1);
                if (Math.abs(delta) > 0.01) tradePnls.add(delta);
            }

            MonteCarloService.SimulationResult mc =
                    monteCarlo.run(tradePnls, capital, ruin, sims);

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("simulations", mc.getSimulations());
            response.put("risk_of_ruin", round(mc.getRiskOfRuin(), 100));
            response.put("median_final_equity", (double) Math.round(mc.getMedianFinalEquity()));

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Monte Carlo failed", e);

            Map<String, Object> error = new HashMap<>();
            error.put("error", e.getMessage());

            return ResponseEntity.internalServerError().body(error);
        }
    }
}