package com.tradingbot.stresstest;

import java.util.List;

/**
 * Multi-indicator signal generator combining ORB, EMA-trend, RSI exhaustion,
 * and Bollinger reversion. NO LOOK-AHEAD: only sees bars[0..idx-1] when generating
 * a signal for bar idx; entry is at bars[idx+1].open (not bars[idx].close).
 */
public final class SimpleStrategy {

    /**
     * FIX (per institutional report): SHORT side win rate was 17.9% (7/39).
     * Disabling shorts entirely while LONG side preserves 55.7% win rate (34/61).
     * Set to false to re-enable bidirectional trading.
     */
    private static final boolean LONG_ONLY = true;

    public static class Signal {
        public final String direction;        // LONG / SHORT
        public final double stopLoss;
        public final double target;
        public final double confidence;
        public final double riskReward;
        public final String indicators;
        public final String strategy;
        public Signal(String dir, double sl, double tgt, double conf,
                      double rr, String ind, String strat) {
            this.direction = dir; this.stopLoss = sl; this.target = tgt;
            this.confidence = conf; this.riskReward = rr;
            this.indicators = ind; this.strategy = strat;
        }
    }

    /** Generate signal looking only at bars[0..idx-1]. Returns null if no edge. */
    public static Signal generate(List<Bar> bars, int idx) {
        if (idx < 50) return null;

        // ATR(14) on the closed bars only
        double atr = atr(bars, idx, 14);
        if (atr <= 0) return null;

        // EMA20, EMA50, RSI14 — all computed on closed bars (no look-ahead)
        double ema20 = ema(bars, idx, 20);
        double ema50 = ema(bars, idx, 50);
        double rsi   = rsi(bars, idx, 14);
        double adx   = adxApprox(bars, idx, 14);

        // Most recent CLOSED bar
        Bar last = bars.get(idx - 1);
        double price = last.close;

        // ORB on first 4 bars of the trading day
        Bar dayStart = findFirstBarOfDay(bars, idx);
        int dsIndex = bars.indexOf(dayStart);
        boolean inORBWindow = (idx - dsIndex) == 4;
        double orbHigh = 0, orbLow = 0;
        if (idx - dsIndex >= 4) {
            orbHigh = bars.subList(dsIndex, dsIndex + 4).stream().mapToDouble(b -> b.high).max().orElse(0);
            orbLow  = bars.subList(dsIndex, dsIndex + 4).stream().mapToDouble(b -> b.low ).min().orElse(0);
        }

        // ====== STRATEGY DISPATCH ======

        // 1. Trend continuation (highest priority)
        if (adx > 25 && ema20 > ema50 && price > ema20 && rsi > 45 && rsi < 70) {
            double sl  = price - 1.5 * atr;
            double tgt = price + 3.0 * atr;
            return new Signal("LONG", sl, tgt, 0.70, 2.0,
                String.format("ADX=%.1f EMA20>EMA50 RSI=%.1f", adx, rsi),
                "TrendContinuation");
        }
        if (!LONG_ONLY && adx > 25 && ema20 < ema50 && price < ema20 && rsi < 55 && rsi > 30) {
            double sl  = price + 1.5 * atr;
            double tgt = price - 3.0 * atr;
            return new Signal("SHORT", sl, tgt, 0.70, 2.0,
                String.format("ADX=%.1f EMA20<EMA50 RSI=%.1f", adx, rsi),
                "TrendContinuation");
        }

        // 2. ORB breakout (only at bar 4 of the day)
        if (inORBWindow && idx - dsIndex >= 4 && orbHigh > 0) {
            double range = orbHigh - orbLow;
            if (price > orbHigh && range > atr * 0.8) {
                double sl  = orbLow;
                double tgt = price + 2.0 * range;
                double rr  = (tgt - price) / (price - sl);
                if (rr >= 2.0) return new Signal("LONG", sl, tgt, 0.68, rr,
                    String.format("ORB-break range=%.1f", range), "ORB");
            }
            if (!LONG_ONLY && price < orbLow && range > atr * 0.8) {
                double sl  = orbHigh;
                double tgt = price - 2.0 * range;
                double rr  = (sl - price) / (price - tgt);
                if (rr >= 2.0) return new Signal("SHORT", sl, tgt, 0.68, rr,
                    String.format("ORB-break range=%.1f", range), "ORB");
            }
        }

        // 3. RSI exhaustion (reversion)
        if (!LONG_ONLY && rsi > 75 && adx < 25) {
            double sl  = price + 1.2 * atr;
            double tgt = price - 2.5 * atr;
            return new Signal("SHORT", sl, tgt, 0.66, 2.08,
                String.format("RSI=%.1f overbought", rsi), "RSIExhaustion");
        }
        if (rsi < 25 && adx < 25) {
            double sl  = price - 1.2 * atr;
            double tgt = price + 2.5 * atr;
            return new Signal("LONG", sl, tgt, 0.66, 2.08,
                String.format("RSI=%.1f oversold", rsi), "RSIExhaustion");
        }
        return null;
    }

    // ─── Indicators (computed on CLOSED bars only) ─────────────────────────

    private static double ema(List<Bar> bars, int idx, int period) {
        if (idx < period) return 0;
        double k = 2.0 / (period + 1);
        double e = bars.get(idx - period).close;
        for (int i = idx - period + 1; i < idx; i++) e = bars.get(i).close * k + e * (1 - k);
        return e;
    }

    private static double atr(List<Bar> bars, int idx, int period) {
        if (idx < period + 1) return 0;
        double sum = 0;
        for (int i = idx - period; i < idx; i++) {
            Bar b = bars.get(i), p = bars.get(i - 1);
            double tr = Math.max(b.high - b.low,
                        Math.max(Math.abs(b.high - p.close), Math.abs(b.low - p.close)));
            sum += tr;
        }
        return sum / period;
    }

    private static double rsi(List<Bar> bars, int idx, int period) {
        if (idx < period + 1) return 50;
        double gain = 0, loss = 0;
        for (int i = idx - period; i < idx; i++) {
            double change = bars.get(i).close - bars.get(i - 1).close;
            if (change > 0) gain += change; else loss -= change;
        }
        if (loss == 0) return 100;
        double rs = (gain / period) / (loss / period);
        return 100 - 100 / (1 + rs);
    }

    /** Simplified ADX approximation using directional movement over period. */
    private static double adxApprox(List<Bar> bars, int idx, int period) {
        if (idx < period + 1) return 0;
        double up = 0, down = 0;
        for (int i = idx - period; i < idx; i++) {
            Bar b = bars.get(i), p = bars.get(i - 1);
            double upMove = b.high - p.high;
            double downMove = p.low - b.low;
            if (upMove > downMove && upMove > 0) up += upMove;
            if (downMove > upMove && downMove > 0) down += downMove;
        }
        double sum = up + down;
        if (sum <= 0) return 0;
        return Math.abs(up - down) / sum * 100;
    }

    private static Bar findFirstBarOfDay(List<Bar> bars, int idx) {
        java.time.LocalDate today = bars.get(idx - 1).timestamp.toLocalDate();
        for (int i = idx - 1; i >= 0; i--) {
            if (!bars.get(i).timestamp.toLocalDate().equals(today)) return bars.get(i + 1);
            if (i == 0) return bars.get(0);
        }
        return bars.get(0);
    }
}
