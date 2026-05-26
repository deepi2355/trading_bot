package com.tradingbot.stresstest;

import java.io.FileWriter;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Standalone runner — does NOT require MySQL, Redis, or any Spring context.
 *
 * USAGE:
 *   java -cp target/classes com.tradingbot.stresstest.StressTestRunner
 *
 * OR with explicit capital:
 *   java -cp target/classes com.tradingbot.stresstest.StressTestRunner 10000
 *
 * Outputs:
 *   stress_test_report.md     — the full brutal report
 *   trades.csv                — every trade row, per the prompt's column list
 *   scenario_summary.csv      — 7 stress scenarios
 */
public final class StressTestRunner {

    public static void main(String[] args) throws Exception {
        double initialCapital = args.length > 0 ? Double.parseDouble(args[0]) : 10_000.0;
        int    targetTrades   = args.length > 1 ? Integer.parseInt(args[1])   : 100;
        long   seed           = args.length > 2 ? Long.parseLong(args[2])     : 20260526L;
        double startPrice     = args.length > 3 ? Double.parseDouble(args[3]) : 24_400.0;

        System.out.println("════════════════════════════════════════════════════════════");
        System.out.println("  NIFTY 50 INTRADAY STRESS TEST — BRUTAL EVALUATION MODE");
        System.out.println("════════════════════════════════════════════════════════════");
        System.out.printf("  Initial capital  : ₹%,.0f%n", initialCapital);
        System.out.printf("  Target trades    : %d%n", targetTrades);
        System.out.printf("  Random seed      : %d%n", seed);
        System.out.printf("  NIFTY base price : ₹%,.0f%n", startPrice);
        System.out.println("════════════════════════════════════════════════════════════\n");

        // ── 1. Base 100-trade simulation across ~30 trading days ──
        ScenarioGenerator.ScenarioData base = ScenarioGenerator.generateMixedRegime(
                30, startPrice, LocalDate.of(2026, 4, 14), seed);

        StressTestEngine.Config cfg = new StressTestEngine.Config();
        cfg.initialCapital = initialCapital;
        cfg.targetTotalTrades = targetTrades;

        StressTestEngine.Result baseRes = StressTestEngine.run(base, cfg);
        MetricsCalculator.Metrics baseMet = MetricsCalculator.compute(
                baseRes.trades, initialCapital, baseRes.avgCapitalDeployed);
        System.out.printf("Base simulation : %d trades, win rate %.1f%%, net ₹%,.0f%n",
                baseRes.trades.size(), baseMet.winRate * 100, baseMet.netProfit);
        if (!baseRes.capitalNote.isEmpty()) System.out.println("  ⚠ " + baseRes.capitalNote);

        // ── 2. Seven stress scenarios ──
        Map<ScenarioGenerator.Scenario, StressTestEngine.Result> stressRes = new EnumMap<>(ScenarioGenerator.Scenario.class);
        Map<ScenarioGenerator.Scenario, MetricsCalculator.Metrics> stressMet = new EnumMap<>(ScenarioGenerator.Scenario.class);
        ScenarioGenerator.Scenario[] scenarios = {
            ScenarioGenerator.Scenario.HIGH_VOL,
            ScenarioGenerator.Scenario.SIDEWAYS,
            ScenarioGenerator.Scenario.GAP_UP,
            ScenarioGenerator.Scenario.GAP_DOWN,
            ScenarioGenerator.Scenario.SUDDEN_REVERSAL,
            ScenarioGenerator.Scenario.NEWS_SPIKE,
            ScenarioGenerator.Scenario.LOW_LIQUIDITY
        };
        for (ScenarioGenerator.Scenario sc : scenarios) {
            ScenarioGenerator.ScenarioData d = ScenarioGenerator.generateScenario(
                    sc, startPrice, LocalDate.of(2026, 5, 26), seed + sc.ordinal());
            StressTestEngine.Config sCfg = new StressTestEngine.Config();
            sCfg.initialCapital = initialCapital;
            sCfg.targetTotalTrades = 5;  // 1 day = 5 trades max
            StressTestEngine.Result r = StressTestEngine.run(d, sCfg);
            MetricsCalculator.Metrics m = MetricsCalculator.compute(
                    r.trades, initialCapital, r.avgCapitalDeployed);
            stressRes.put(sc, r);
            stressMet.put(sc, m);
            System.out.printf("Stress  %-18s : %d trades, net ₹%+,.0f%n",
                    sc, r.trades.size(), m.netProfit);
        }

        // ── 3. AI quality audit ──
        List<AIQualityAuditor.Finding> audit = AIQualityAuditor.auditFreshSimulation(baseRes);

        // ── 4. Scalability across capital tiers ──
        System.out.println("\nRunning scalability tiers (₹10K → ₹10L)...");
        List<ScalabilityAnalyzer.TierResult> scal = ScalabilityAnalyzer.analyze(base, 100);

        // ── 5. Build report ──
        String report = BrutalReportBuilder.build(
                initialCapital, baseRes, baseMet, stressRes, stressMet, audit, scal);

        Path reportPath = Paths.get("stress_test_report.md");
        Files.writeString(reportPath, report);
        System.out.println("\n✓ Report written:  " + reportPath.toAbsolutePath());

        // ── 6. CSV trade log ──
        try (PrintWriter pw = new PrintWriter(new FileWriter("trades.csv"))) {
            pw.println(Trade.csvHeader());
            for (Trade t : baseRes.trades) pw.println(t.toCsvRow());
        }
        System.out.println("✓ Trades CSV     :  " + Paths.get("trades.csv").toAbsolutePath());

        // ── 7. Scenario summary CSV ──
        try (PrintWriter pw = new PrintWriter(new FileWriter("scenario_summary.csv"))) {
            pw.println("scenario,trades,win_rate,net_pnl,max_dd_pct,profit_factor,sharpe");
            for (ScenarioGenerator.Scenario sc : scenarios) {
                MetricsCalculator.Metrics m = stressMet.get(sc);
                pw.printf("%s,%d,%.4f,%.2f,%.4f,%.4f,%.4f%n",
                        sc, m.totalTrades, m.winRate, m.netProfit,
                        m.maxDrawdown, m.profitFactor, m.sharpe);
            }
        }
        System.out.println("✓ Scenario CSV   :  " + Paths.get("scenario_summary.csv").toAbsolutePath());

        // ── 8. Console summary ──
        System.out.println("\n──────────── HEADLINE NUMBERS ────────────");
        System.out.printf("Total trades        : %d / %d%n", baseRes.trades.size(), targetTrades);
        System.out.printf("Win rate            : %.2f%%%n", baseMet.winRate * 100);
        System.out.printf("Net P&L             : ₹%,.2f (%.2f%% on capital)%n",
                baseMet.netProfit, 100.0 * baseMet.netProfit / initialCapital);
        System.out.printf("Profit factor       : %.3f%n", baseMet.profitFactor);
        System.out.printf("Sharpe (REAL)       : %.3f%n", baseMet.sharpe);
        System.out.printf("Sortino             : %.3f%n", baseMet.sortino);
        System.out.printf("Max drawdown        : %.2f%%%n", baseMet.maxDrawdown);
        System.out.printf("Expectancy/trade    : ₹%,.2f%n", baseMet.expectancy);
        System.out.printf("Probability of ruin : %.4f%%%n", baseMet.probabilityOfRuin * 100);
        System.out.println("──────────────────────────────────────────");
        System.out.println("\nFull brutal report: stress_test_report.md");
    }
}
