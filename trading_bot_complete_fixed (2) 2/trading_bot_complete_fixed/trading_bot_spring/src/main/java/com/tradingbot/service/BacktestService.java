package com.tradingbot.service;

import com.tradingbot.config.TradingProperties;
import com.tradingbot.model.dto.OHLCVBar;
import com.tradingbot.model.dto.TradeSignal;
import com.tradingbot.model.enums.MarketRegime;
import com.tradingbot.model.enums.TradeDirection;
import com.tradingbot.strategy.BaseStrategy;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Stream;

@Service
@Slf4j
@RequiredArgsConstructor
public class BacktestService {

    private final List<BaseStrategy> strategies;
    private final RegimeDetectionService regime;
    private final TradingProperties props;

    private static final double COMMISSION_PCT = 0.0003;
    private static final double SLIPPAGE_PCT = 0.0002;

    @Data
    @Builder
    public static class BacktestResult {
        private int totalTrades, winTrades, lossTrades;
        private double winRate, totalPnl;

        // ✅ REQUIRED FOR OTHER SERVICES
        private double cagr;
        private double sharpe;
        private double maxDrawdownPct;


        private double sortino;
        private double calmar;
        private double profitFactor;
        private double expectancy;
        private double riskOfRuin;


        private List<Double> equityCurve;
        private Map<String, Double> monthlyReturns;
        private List<TradeLog> tradeLogs;

        @Data
        @Builder
        public static class TradeLog {
            private int tradeNumber;
            private double pnl;
            private double capitalAfterTrade;
        }
    }

    public BacktestResult run(OHLCVBar[] bars, double initialCapital, String symbol) {

        if (bars == null || bars.length < 100) {
            log.warn("Not enough data");
            return empty();
        }

        double capital = initialCapital;
        int dailyTrades = 0;
        String lastDate = "";

        List<Double> equityCurve = new ArrayList<>();
        List<Double> wins = new ArrayList<>();
        List<Double> losses = new ArrayList<>();
        Map<String, Double> monthly = new LinkedHashMap<>();

        List<BacktestResult.TradeLog> tradeLogs = new ArrayList<>();

        int tradeCount = 0;
        int maxTrades = 100;

        equityCurve.add(capital);

        for (int i = 100; i < bars.length - 1; i++) {

            if (tradeCount >= maxTrades) break;

            try {
                final int idx = i;
                OHLCVBar bar = bars[idx];

                if (bar == null) {
                    equityCurve.add(capital);
                    continue;
                }

                String date = bar.getTimestamp() != null
                        ? bar.getTimestamp().toLocalDate().toString()
                        : String.valueOf(idx);

                if (!date.equals(lastDate)) {
                    dailyTrades = 0;
                    lastDate = date;
                }

                if (dailyTrades >= props.getMaxTradesPerDay()) {
                    equityCurve.add(capital);
                    continue;
                }

                int start = Math.max(0, idx - 250);
                if (idx - start < 50) {
                    equityCurve.add(capital);
                    continue;
                }

                OHLCVBar[] window = Arrays.copyOfRange(bars, start, idx);

                MarketRegime r;
                try {
                    r = regime.detect(window, 15.0, 1.0).getRegime();
                } catch (Exception e) {
                    equityCurve.add(capital);
                    continue;
                }

                Optional<TradeSignal> bestOpt = strategies.stream()
                        .filter(s -> s.isRegimeCompatible(r))
                        .flatMap(s -> {
                            try {
                                return s.generateSignal(symbol, window, r).stream();
                            } catch (Exception ex) {
                                return Stream.<TradeSignal>empty();
                            }
                        })
                        .filter(s -> s != null && s.isValid(
                                props.getRisk().getMinConfidence(),
                                props.getRisk().getMinRiskReward()))
                        .max(Comparator.comparingDouble(s ->
                                s.getConfidence() * s.getRiskReward()));

                if (bestOpt.isEmpty()) {
                    equityCurve.add(capital);
                    continue;
                }

                TradeSignal best = bestOpt.get();

                double slDist = Math.abs(bar.getClose() - best.getStopLoss());
                if (slDist == 0) {
                    equityCurve.add(capital);
                    continue;
                }

                // FIX (lot-size bug): NIFTY lot is 75 since April 2024, not 50
                final int LOT_SIZE = 75;
                int qty = (int) Math.max(LOT_SIZE,
                        Math.round(capital * 0.01 / slDist / LOT_SIZE) * LOT_SIZE);

                // FIX (look-ahead bug): enter at NEXT bar's OPEN. You cannot act on
                // bar[idx].close at the moment bar[idx] opens — that close is unknown
                // until the bar completes. Real intraday execution is next-bar-open.
                if (idx + 1 >= bars.length) {
                    equityCurve.add(capital);
                    continue;
                }
                OHLCVBar entryBar = bars[idx + 1];
                double entry = entryBar.getOpen() *
                        (1 + (best.getDirection() == TradeDirection.LONG
                                ? SLIPPAGE_PCT : -SLIPPAGE_PCT));

                double[] exitResult = simulateExit(bars, idx + 1, best);
                double exit = exitResult[0];

                double commission = (entry + exit) * qty * COMMISSION_PCT;

                double pnl = (best.getDirection() == TradeDirection.LONG
                        ? (exit - entry) * qty
                        : (entry - exit) * qty) - commission;

                capital += pnl;
                dailyTrades++;
                tradeCount++;

                equityCurve.add(capital);

                // ✅ TRADE LOGGING
                tradeLogs.add(BacktestResult.TradeLog.builder()
                        .tradeNumber(tradeCount)
                        .pnl(pnl)
                        .capitalAfterTrade(capital)
                        .build());

                if (pnl > 0) wins.add(pnl);
                else losses.add(pnl);

                String month = date.length() >= 7 ? date.substring(0, 7) : date;
                monthly.merge(month, pnl, Double::sum);

            } catch (Exception e) {
                log.error("Error at index {}", i, e);
                equityCurve.add(capital);
            }
        }

        // ─── REAL METRICS (replaces the broken winRate*2 / bar-count-CAGR) ───
        double totalPnl = capital - initialCapital;
        double winRate  = tradeCount == 0 ? 0 : (double) wins.size() / tradeCount;

        // Max drawdown (% from peak)
        double peak = equityCurve.get(0);
        double maxDrawdown = 0;
        for (double eq : equityCurve) {
            peak = Math.max(peak, eq);
            double dd = (eq - peak) / peak * 100;
            maxDrawdown = Math.min(maxDrawdown, dd);
        }

        // FIX (CAGR bug): use actual calendar time spanning the bar data,
        // not equityCurve.size()/252 (which counts BARS, not days, and inflates CAGR 6-25x).
        double cagr = 0;
        if (bars[0].getTimestamp() != null && bars[bars.length - 1].getTimestamp() != null
                && initialCapital > 0) {
            long days = java.time.temporal.ChronoUnit.DAYS.between(
                    bars[0].getTimestamp().toLocalDate(),
                    bars[bars.length - 1].getTimestamp().toLocalDate());
            double years = Math.max(1, days) / 365.0;
            cagr = (Math.pow(capital / initialCapital, 1.0 / years) - 1) * 100;
        }

        // FIX (Sharpe bug): real Sharpe from per-trade return series, annualized.
        // The previous formula 'winRate * 2' was mathematically meaningless.
        double sharpe = 0, sortino = 0;
        List<Double> tradeReturns = new ArrayList<>();
        for (int k = 1; k < equityCurve.size(); k++) {
            double prev = equityCurve.get(k - 1);
            if (prev > 0) tradeReturns.add((equityCurve.get(k) - prev) / prev);
        }
        if (tradeReturns.size() > 1) {
            double mean = tradeReturns.stream().mapToDouble(Double::doubleValue).average().orElse(0);
            double var  = tradeReturns.stream().mapToDouble(r -> (r - mean) * (r - mean)).average().orElse(0);
            double std  = Math.sqrt(var);
            // ~252 trading days × ~5 trades/day cap = ~1260 trades/year scaling factor for IID returns
            double annFactor = Math.sqrt(1260);
            double dailyRf   = 0.07 / 252.0;
            sharpe = std == 0 ? 0 : (mean - dailyRf) / std * annFactor;
            double downVar = tradeReturns.stream().filter(r -> r < 0)
                    .mapToDouble(r -> r * r).average().orElse(0);
            double downStd = Math.sqrt(downVar);
            sortino = downStd == 0 ? 0 : (mean - dailyRf) / downStd * annFactor;
        }

        // FIX (missing metrics): profit factor, expectancy, risk-of-ruin, calmar.
        double grossProfit = wins.stream().mapToDouble(Double::doubleValue).sum();
        double grossLoss   = losses.stream().mapToDouble(Double::doubleValue).sum(); // negative
        double profitFactor = grossLoss == 0 ? 0 : grossProfit / Math.abs(grossLoss);
        double expectancy   = tradeCount == 0 ? 0 : totalPnl / tradeCount;
        double avgLossAbs   = losses.isEmpty() ? 1 :
                Math.abs(losses.stream().mapToDouble(Double::doubleValue).average().orElse(-1));
        double edge = expectancy / Math.max(1, avgLossAbs);
        double riskOfRuin;
        if (edge <= 0)       riskOfRuin = 1.0;
        else if (edge >= 1)  riskOfRuin = 0.0;
        else {
            double n = (initialCapital * 0.5) / Math.max(1, avgLossAbs);
            riskOfRuin = Math.pow((1 - edge) / (1 + edge), n);
        }
        double calmar = maxDrawdown == 0 ? 0 : Math.abs(cagr / maxDrawdown);

        log.info("Backtest done: trades={} winRate={} sharpe={} sortino={} maxDD={}% PF={} expectancy={} RoR={}",
                tradeCount, String.format("%.2f", winRate), String.format("%.2f", sharpe),
                String.format("%.2f", sortino), String.format("%.2f", maxDrawdown),
                String.format("%.2f", profitFactor), String.format("%.2f", expectancy),
                String.format("%.4f", riskOfRuin));

        return BacktestResult.builder()
                .totalTrades(tradeCount)
                .winTrades(wins.size())
                .lossTrades(losses.size())
                .winRate(winRate)
                .totalPnl(totalPnl)
                .cagr(cagr)
                .sharpe(sharpe)
                .sortino(sortino)
                .calmar(calmar)
                .profitFactor(profitFactor)
                .expectancy(expectancy)
                .riskOfRuin(riskOfRuin)
                .maxDrawdownPct(maxDrawdown)
                .equityCurve(equityCurve)
                .monthlyReturns(monthly)
                .tradeLogs(tradeLogs)
                .build();
    }

    private double[] simulateExit(OHLCVBar[] bars, int entryBar, TradeSignal sig) {

        int max = Math.min(entryBar + 21, bars.length);

        for (int j = entryBar + 1; j < max; j++) {
            OHLCVBar b = bars[j];

            if (sig.getDirection() == TradeDirection.LONG) {
                if (b.getLow() <= sig.getStopLoss())
                    return new double[]{sig.getStopLoss() * (1 - SLIPPAGE_PCT)};
                if (b.getHigh() >= sig.getTarget1())
                    return new double[]{sig.getTarget1() * (1 - SLIPPAGE_PCT)};
            } else {
                if (b.getHigh() >= sig.getStopLoss())
                    return new double[]{sig.getStopLoss() * (1 + SLIPPAGE_PCT)};
                if (b.getLow() <= sig.getTarget1())
                    return new double[]{sig.getTarget1() * (1 + SLIPPAGE_PCT)};
            }
        }

        int last = Math.min(entryBar + 20, bars.length - 1);
        return new double[]{bars[last].getClose()};
    }

    private BacktestResult empty() {
        return BacktestResult.builder()
                .totalTrades(0)
                .equityCurve(List.of())
                .monthlyReturns(Map.of())
                .tradeLogs(List.of())
                .cagr(0)
                .sharpe(0)
                .maxDrawdownPct(0)
                .build();
        
    }
}
