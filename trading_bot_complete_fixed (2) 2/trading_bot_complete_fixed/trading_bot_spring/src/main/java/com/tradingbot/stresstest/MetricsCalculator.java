package com.tradingbot.stresstest;

import java.util.ArrayList;
import java.util.List;

/**
 * REAL metrics — not the broken winRate*2 Sharpe in BacktestService.
 * All metrics computed from actual trade-level P&L series.
 */
public final class MetricsCalculator {

    public static class Metrics {
        public int totalTrades, winTrades, lossTrades;
        public double winRate, lossRate;
        public double grossProfit, grossLoss, netProfit;
        public double profitFactor;            // grossProfit / |grossLoss|
        public double sharpe;                  // annualized
        public double sortino;                 // annualized, only downside dev
        public double maxDrawdown;             // % of peak
        public double maxDrawdownRupees;
        public double recoveryFactor;          // netProfit / maxDrawdownRupees
        public double expectancy;              // ₹ per trade
        public double avgWin, avgLoss;
        public double largestWin, largestLoss;
        public int maxConsecWins, maxConsecLosses;
        public double riskAdjustedReturn;      // netProfit% / maxDrawdown%
        public double avgTradeDurationMinutes;
        public double tradeFrequencyConsistency; // CoV of trades-per-day (lower = better)
        public double capitalUtilizationPct;
        public double probabilityOfRuin;       // analytical estimate
        public List<Double> equityCurve = new ArrayList<>();
    }

    public static Metrics compute(List<Trade> trades, double initialCapital,
                                  double avgCapitalDeployed) {
        Metrics m = new Metrics();
        m.totalTrades = trades.size();
        if (m.totalTrades == 0) {
            m.equityCurve.add(initialCapital);
            return m;
        }

        double capital = initialCapital;
        double peak = initialCapital;
        double maxDDRupees = 0;
        m.equityCurve.add(capital);

        int consecW = 0, consecL = 0;
        List<Double> dailyReturns = new ArrayList<>();
        java.time.LocalDate currentDay = null;
        double dayStartCapital = capital;
        int dayTradeCount = 0;
        java.util.Map<java.time.LocalDate, Integer> tradesPerDay = new java.util.LinkedHashMap<>();

        for (Trade t : trades) {
            // P&L aggregation
            if (t.netPnl > 0) {
                m.winTrades++;
                m.grossProfit += t.netPnl;
                m.avgWin += t.netPnl;
                m.largestWin = Math.max(m.largestWin, t.netPnl);
                consecW++;
                m.maxConsecWins = Math.max(m.maxConsecWins, consecW);
                consecL = 0;
            } else {
                m.lossTrades++;
                m.grossLoss += t.netPnl;       // negative
                m.avgLoss += t.netPnl;
                m.largestLoss = Math.min(m.largestLoss, t.netPnl);
                consecL++;
                m.maxConsecLosses = Math.max(m.maxConsecLosses, consecL);
                consecW = 0;
            }

            // Equity & drawdown
            capital += t.netPnl;
            m.equityCurve.add(capital);
            peak = Math.max(peak, capital);
            double ddRupees = peak - capital;
            maxDDRupees = Math.max(maxDDRupees, ddRupees);

            // Daily aggregation for return series
            java.time.LocalDate d = t.exitTime != null ? t.exitTime.toLocalDate() : t.entryTime.toLocalDate();
            if (currentDay == null) { currentDay = d; dayStartCapital = capital - t.netPnl; }
            if (!d.equals(currentDay)) {
                dailyReturns.add((capital - t.netPnl - dayStartCapital) / dayStartCapital);
                tradesPerDay.merge(currentDay, dayTradeCount, Integer::sum);
                currentDay = d;
                dayStartCapital = capital - t.netPnl;
                dayTradeCount = 0;
            }
            dayTradeCount++;
        }
        // Flush final day
        if (currentDay != null) {
            dailyReturns.add((capital - dayStartCapital) / Math.max(1, dayStartCapital));
            tradesPerDay.merge(currentDay, dayTradeCount, Integer::sum);
        }

        m.netProfit = capital - initialCapital;
        m.winRate   = (double) m.winTrades / m.totalTrades;
        m.lossRate  = (double) m.lossTrades / m.totalTrades;
        m.avgWin    = m.winTrades  > 0 ? m.avgWin  / m.winTrades  : 0;
        m.avgLoss   = m.lossTrades > 0 ? m.avgLoss / m.lossTrades : 0;
        m.profitFactor = m.grossLoss == 0 ? 0 : m.grossProfit / Math.abs(m.grossLoss);
        m.maxDrawdownRupees = maxDDRupees;
        m.maxDrawdown       = peak > 0 ? maxDDRupees / peak * 100 : 0;
        m.recoveryFactor    = maxDDRupees == 0 ? 0 : m.netProfit / maxDDRupees;
        m.expectancy        = m.netProfit / m.totalTrades;

        // Real Sharpe — annualized assuming 252 trading days
        if (dailyReturns.size() > 1) {
            double mean = dailyReturns.stream().mapToDouble(Double::doubleValue).average().orElse(0);
            double variance = dailyReturns.stream()
                    .mapToDouble(r -> (r - mean) * (r - mean)).average().orElse(0);
            double std = Math.sqrt(variance);
            double rf = 0.07 / 252.0;          // 7% annual ≈ daily risk-free
            m.sharpe = std == 0 ? 0 : (mean - rf) / std * Math.sqrt(252);

            // Sortino — only downside deviation
            double downsideVar = dailyReturns.stream()
                    .filter(r -> r < 0)
                    .mapToDouble(r -> r * r).average().orElse(0);
            double downsideStd = Math.sqrt(downsideVar);
            m.sortino = downsideStd == 0 ? 0 : (mean - rf) / downsideStd * Math.sqrt(252);
        }

        // Holding-time average
        m.avgTradeDurationMinutes = trades.stream()
                .mapToLong(Trade::holdingMinutes).average().orElse(0);

        // Frequency consistency: coefficient of variation of trades/day
        if (tradesPerDay.size() > 1) {
            double meanT = tradesPerDay.values().stream().mapToInt(i -> i).average().orElse(0);
            double varT  = tradesPerDay.values().stream()
                    .mapToDouble(i -> (i - meanT) * (i - meanT)).average().orElse(0);
            m.tradeFrequencyConsistency = meanT == 0 ? 0 : Math.sqrt(varT) / meanT;
        }

        // Capital utilization
        m.capitalUtilizationPct = initialCapital == 0 ? 0
                : (avgCapitalDeployed / initialCapital) * 100;

        // Risk-adjusted return = return% / dd%
        double retPct = initialCapital == 0 ? 0 : (m.netProfit / initialCapital) * 100;
        m.riskAdjustedReturn = m.maxDrawdown == 0 ? 0 : retPct / m.maxDrawdown;

        // Probability of ruin (analytical, ruin = -50% from peak)
        // Approximation: P(ruin) ≈ ((1-edge)/(1+edge))^(capital/avgRisk)
        double avgRisk = m.avgLoss == 0 ? 1 : Math.abs(m.avgLoss);
        double edge = m.expectancy / avgRisk;
        if (edge <= 0) {
            m.probabilityOfRuin = 1.0;
        } else if (edge >= 1) {
            m.probabilityOfRuin = 0.0;
        } else {
            double n = (initialCapital * 0.5) / avgRisk;
            m.probabilityOfRuin = Math.pow((1 - edge) / (1 + edge), n);
        }
        return m;
    }
}
