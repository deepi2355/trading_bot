package com.tradingbot.service;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Monte Carlo Simulation Service
 *
 * Required by the master prompt for robust backtesting validation.
 * Runs N simulations by randomly re-ordering historical trade returns
 * to answer: "How likely is the strategy to survive?"
 *
 * Provides:
 *   - Risk of ruin (% of simulations ending below threshold)
 *   - Percentile equity curves (5th, 25th, 50th, 75th, 95th)
 *   - Value at Risk (VaR) and Conditional VaR (CVaR)
 *   - Expected worst drawdown across simulations
 */
@Service
@Slf4j
public class MonteCarloService {

    private static final int DEFAULT_SIMULATIONS = 1_000;
    private static final Random RNG = new Random(42L);

    // ─── Public API ───────────────────────────────────────────────────────────

    /**
     * Run Monte Carlo simulation on a sequence of trade PnL values.
     *
     * @param tradePnls      List of individual trade PnL values (positive = win, negative = loss)
     * @param initialCapital Starting capital
     * @param ruinThreshold  Fraction of initial capital below which = "ruin" (e.g. 0.5 = 50% loss)
     * @param simulations    Number of Monte Carlo paths
     * @return               SimulationResult with all statistics
     */
    public SimulationResult run(List<Double> tradePnls, double initialCapital,
                                double ruinThreshold, int simulations) {
        if (tradePnls == null || tradePnls.isEmpty()) return SimulationResult.empty();

        int    n           = tradePnls.size();
        double ruinLevel   = initialCapital * ruinThreshold;
        int    ruinCount   = 0;
        double maxDrawdownSum = 0;

        // Store final equity for each simulation for percentile calculation
        double[] finalEquities = new double[simulations];
        double[] maxDrawdowns  = new double[simulations];

        // Store the median equity curve (we collect all curves, pick median path)
        List<List<Double>> allCurves = new ArrayList<>();

        for (int sim = 0; sim < simulations; sim++) {
            // Shuffle trade order
            List<Double> shuffled = new ArrayList<>(tradePnls);
            Collections.shuffle(shuffled, RNG);

            double equity   = initialCapital;
            double peak     = initialCapital;
            double maxDD    = 0;
            boolean ruined  = false;

            List<Double> curve = new ArrayList<>();
            curve.add(equity);

            for (double pnl : shuffled) {
                equity += pnl;
                if (equity > peak) peak = equity;
                double dd = (peak - equity) / peak;
                if (dd > maxDD) maxDD = dd;
                curve.add(equity);

                if (equity <= ruinLevel) { ruined = true; }
            }

            if (ruined) ruinCount++;
            finalEquities[sim] = equity;
            maxDrawdowns[sim]  = maxDD;
            maxDrawdownSum    += maxDD;

            if (allCurves.size() < 500) allCurves.add(curve); // cap storage
        }

        Arrays.sort(finalEquities);
        Arrays.sort(maxDrawdowns);

        double riskOfRuin   = (double) ruinCount / simulations;
        double avgMaxDD     = maxDrawdownSum / simulations;
        double medianFinal  = finalEquities[simulations / 2];

        // Percentile final equities
        double p5  = finalEquities[(int)(simulations * 0.05)];
        double p25 = finalEquities[(int)(simulations * 0.25)];
        double p75 = finalEquities[(int)(simulations * 0.75)];
        double p95 = finalEquities[(int)(simulations * 0.95)];

        // VaR 95: worst 5% of outcomes
        double var95 = initialCapital - p5;
        // CVaR 95: expected loss given we're in the worst 5%
        double cvar95 = 0;
        int cvarCount = (int)(simulations * 0.05);
        for (int i = 0; i < cvarCount; i++) cvar95 += (initialCapital - finalEquities[i]);
        cvar95 = cvarCount > 0 ? cvar95 / cvarCount : var95;

        // Build percentile equity curves (5th, 50th, 95th)
        List<Double> curve5   = buildPercentileCurve(allCurves, 0.05, n);
        List<Double> curve50  = buildPercentileCurve(allCurves, 0.50, n);
        List<Double> curve95  = buildPercentileCurve(allCurves, 0.95, n);

        log.info("Monte Carlo [{} sims, {} trades]: RoR={}% AvgMaxDD={}% P50=₹{} VaR95=₹{}",
                simulations, n, String.format("%.1f", riskOfRuin * 100),
                String.format("%.1f", avgMaxDD * 100), (long) medianFinal, (long) var95);

        return SimulationResult.builder()
                .simulations(simulations)
                .tradeCount(n)
                .initialCapital(initialCapital)
                .riskOfRuin(riskOfRuin)
                .avgMaxDrawdown(avgMaxDD)
                .medianFinalEquity(medianFinal)
                .p5FinalEquity(p5).p25FinalEquity(p25)
                .p75FinalEquity(p75).p95FinalEquity(p95)
                .valueAtRisk95(var95)
                .conditionalVaR95(cvar95)
                .worstCaseDrawdown(maxDrawdowns[0])   // sorted ascending → worst at [0]
                .medianMaxDrawdown(maxDrawdowns[simulations / 2])
                .curve5th(curve5).curve50th(curve50).curve95th(curve95)
                .build();
    }

    /** Convenience overload with defaults */
    public SimulationResult run(List<Double> tradePnls, double initialCapital) {
        return run(tradePnls, initialCapital, 0.50, DEFAULT_SIMULATIONS);
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    /**
     * Build a percentile equity curve across all simulation paths.
     * At each time step t, takes the p-th percentile equity value.
     */
    private List<Double> buildPercentileCurve(List<List<Double>> allCurves,
                                               double percentile, int targetLength) {
        if (allCurves.isEmpty()) return List.of();
        int len = targetLength + 1;
        List<Double> result = new ArrayList<>(len);

        for (int t = 0; t < len; t++) {
            final int step = t;
            double[] values = allCurves.stream()
                    .filter(c -> step < c.size())
                    .mapToDouble(c -> c.get(step))
                    .sorted()
                    .toArray();
            if (values.length == 0) { result.add(0.0); continue; }
            int idx = (int)(values.length * percentile);
            result.add(values[Math.min(idx, values.length - 1)]);
        }
        return result;
    }

    // ─── Result DTO ───────────────────────────────────────────────────────────

    @Data
    @lombok.Builder
    public static class SimulationResult {
        private int    simulations;
        private int    tradeCount;
        private double initialCapital;
        private double riskOfRuin;           // 0.0 – 1.0
        private double avgMaxDrawdown;       // 0.0 – 1.0 (fraction)
        private double medianFinalEquity;
        private double p5FinalEquity;
        private double p25FinalEquity;
        private double p75FinalEquity;
        private double p95FinalEquity;
        private double valueAtRisk95;        // absolute ₹ loss
        private double conditionalVaR95;     // absolute ₹ expected loss in worst 5%
        private double worstCaseDrawdown;    // worst single simulation max drawdown
        private double medianMaxDrawdown;
        private List<Double> curve5th;       // 5th percentile equity curve
        private List<Double> curve50th;      // median equity curve
        private List<Double> curve95th;      // 95th percentile equity curve

        public static SimulationResult empty() {
            return SimulationResult.builder()
                    .simulations(0).tradeCount(0).riskOfRuin(1.0).build();
        }
    }
}
