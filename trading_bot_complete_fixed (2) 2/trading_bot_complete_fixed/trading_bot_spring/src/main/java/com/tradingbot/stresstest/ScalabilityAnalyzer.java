package com.tradingbot.stresstest;

import java.util.ArrayList;
import java.util.List;

/**
 * Tests strategy viability across capital tiers: ₹10K → ₹10L.
 * Each tier runs the same scenario but with capital adjusted, and reports
 * whether trades were even possible and the cost-drag impact.
 */
public final class ScalabilityAnalyzer {

    public static class TierResult {
        public final double capital;
        public final int trades;
        public final double netPnl;
        public final double returnPct;
        public final double maxDrawdownPct;
        public final String executionGrade;
        public final String issues;
        public TierResult(double cap, int tr, double pnl, double ret,
                          double dd, String grade, String issues) {
            this.capital = cap; this.trades = tr; this.netPnl = pnl;
            this.returnPct = ret; this.maxDrawdownPct = dd;
            this.executionGrade = grade; this.issues = issues;
        }
    }

    public static List<TierResult> analyze(ScenarioGenerator.ScenarioData data,
                                           int targetTrades) {
        double[] tiers = { 10_000, 50_000, 1_00_000, 3_00_000, 5_00_000, 10_00_000 };
        List<TierResult> out = new ArrayList<>();

        for (double cap : tiers) {
            StressTestEngine.Config cfg = new StressTestEngine.Config();
            cfg.initialCapital = cap;
            cfg.targetTotalTrades = targetTrades;
            cfg.useOptionsForLowCapital = false; // strict — only futures
            StressTestEngine.Result res = StressTestEngine.run(data, cfg);

            MetricsCalculator.Metrics m = MetricsCalculator.compute(
                    res.trades, cap, res.avgCapitalDeployed);

            String grade, issues;
            if (res.trades.isEmpty()) {
                grade = "FAIL"; issues = "Insufficient margin for even 1 lot futures";
            } else if (cap < 3_00_000) {
                grade = "MARGINAL"; issues = "1 lot only, no scaling possible";
            } else if (cap < 10_00_000) {
                grade = "GOOD"; issues = "1-2 lots, slippage minimal";
            } else if (cap < 50_00_000) {
                grade = "GOOD"; issues = "2-4 lots, slippage stable";
            } else {
                grade = "DEGRADED"; issues = "Market impact begins, 5-15% edge erosion";
            }

            double retPct = (m.netProfit / cap) * 100;
            out.add(new TierResult(cap, res.trades.size(), m.netProfit, retPct,
                    m.maxDrawdown, grade, issues));
        }
        return out;
    }
}
