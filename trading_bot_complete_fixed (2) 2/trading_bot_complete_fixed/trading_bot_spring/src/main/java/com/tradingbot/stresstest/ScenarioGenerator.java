package com.tradingbot.stresstest;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Generates synthetic but realistic NIFTY OHLCV data for various market scenarios.
 * Uses geometric Brownian motion with regime-specific drift/vol.
 * Seeded for reproducibility — same seed → same data.
 */
public final class ScenarioGenerator {

    public enum Scenario {
        NORMAL,           // Baseline mixed regime
        HIGH_VOL,         // VIX 28-35
        SIDEWAYS,         // ADX < 15, choppy
        GAP_UP,           // +0.8% gap open
        GAP_DOWN,         // -0.8% gap open
        SUDDEN_REVERSAL,  // V-shape mid-session
        NEWS_SPIKE,       // 0.6% spike + retracement
        LOW_LIQUIDITY     // half volume, wider intrabar
    }

    public static class ScenarioData {
        public final Scenario scenario;
        public final List<Bar> bars;
        public final double vix;
        public final boolean lowLiquidity;
        public ScenarioData(Scenario s, List<Bar> bars, double vix, boolean lowLiq) {
            this.scenario = s; this.bars = bars; this.vix = vix; this.lowLiquidity = lowLiq;
        }
    }

    /**
     * Generate N trading days of 15-min bars (25 bars/day).
     * Mixed regime — used for the main 100-trade simulation.
     */
    public static ScenarioData generateMixedRegime(int tradingDays, double startPrice,
                                                   LocalDate startDate, long seed) {
        Random rng = new Random(seed);
        List<Bar> bars = new ArrayList<>();
        double price = startPrice;
        LocalDate day = startDate;
        int daysAdded = 0;
        int dayIndex = 0;

        while (daysAdded < tradingDays) {
            // Skip weekends
            if (day.getDayOfWeek().getValue() >= 6) { day = day.plusDays(1); continue; }

            // Each day has a regime — but reality: trends are weaker, choppier than backtest assumes
            int regime = rng.nextInt(4);    // 0=trend up, 1=trend down, 2=range, 3=volatile
            double dailyDrift = switch (regime) {
                case 0 -> 0.00025;
                case 1 -> -0.00025;
                case 2 -> 0.00002;
                default -> 0.0;
            };
            double dailyVol = switch (regime) {
                case 0, 1 -> 0.0032;
                case 2 -> 0.0024;
                default -> 0.0065;
            };
            // Stop-hunt noise: 30% chance per day of a fake break that reverses
            boolean stopHuntDay = rng.nextDouble() < 0.30;

            // Possible gap
            double gapPct = (regime == 3) ? rng.nextGaussian() * 0.004 : rng.nextGaussian() * 0.0015;
            price = price * (1 + gapPct);

            LocalTime t = LocalTime.of(9, 15);
            for (int i = 0; i < 25; i++) {
                double r = rng.nextGaussian() * dailyVol + dailyDrift / 25.0;
                // Stop-hunt: on bar 6-8, fake spike against the trend that gets stopped out
                if (stopHuntDay && i >= 6 && i <= 8) {
                    double dir = (regime == 0) ? -1 : (regime == 1) ? 1 : (rng.nextBoolean() ? 1 : -1);
                    r += dir * 0.003;
                }
                double newPrice = price * (1 + r);
                // Wider intrabar ranges = more stops triggered
                double high = Math.max(price, newPrice) * (1 + Math.abs(rng.nextGaussian()) * 0.0015);
                double low  = Math.min(price, newPrice) * (1 - Math.abs(rng.nextGaussian()) * 0.0015);
                long vol = 80000 + (long)(rng.nextDouble() * 60000);

                LocalDateTime ts = LocalDateTime.of(day, t);
                bars.add(new Bar(ts, price, high, low, newPrice, vol));
                price = newPrice;
                t = t.plusMinutes(15);
            }
            day = day.plusDays(1);
            daysAdded++;
            dayIndex++;
        }
        return new ScenarioData(Scenario.NORMAL, bars, 14.5, false);
    }

    /**
     * Generate stress scenario: 2 days of NORMAL warm-up bars followed by 1 stress day.
     * Returns 75 bars total — sufficient for strategy warm-up (needs 50).
     */
    public static ScenarioData generateScenario(Scenario sc, double startPrice,
                                                LocalDate date, long seed) {
        Random rng = new Random(seed);
        List<Bar> bars = new ArrayList<>();

        // ── 2 warm-up days (50 bars) of normal mixed regime ──
        LocalDate warmDay = date.minusDays(4);
        double price = startPrice;
        int warmDays = 0;
        while (warmDays < 2) {
            if (warmDay.getDayOfWeek().getValue() >= 6) { warmDay = warmDay.plusDays(1); continue; }
            LocalTime tw = LocalTime.of(9, 15);
            for (int i = 0; i < 25; i++) {
                double r = rng.nextGaussian() * 0.0025;
                double np = price * (1 + r);
                double h = Math.max(price, np) * (1 + Math.abs(rng.nextGaussian()) * 0.0008);
                double l = Math.min(price, np) * (1 - Math.abs(rng.nextGaussian()) * 0.0008);
                bars.add(new Bar(LocalDateTime.of(warmDay, tw), price, h, l, np, 100000));
                price = np;
                tw = tw.plusMinutes(15);
            }
            warmDay = warmDay.plusDays(1);
            warmDays++;
        }

        double vix = 14.5;
        boolean lowLiq = false;

        double gap = 0;
        double dailyVol = 0.0025;
        double drift = 0.0;

        switch (sc) {
            case HIGH_VOL -> { dailyVol = 0.006; vix = 30.0; }
            case SIDEWAYS -> { dailyVol = 0.0009; drift = 0.0; }
            case GAP_UP   -> { gap = 0.008; dailyVol = 0.003; }
            case GAP_DOWN -> { gap = -0.008; dailyVol = 0.003; }
            case SUDDEN_REVERSAL -> { dailyVol = 0.004; }
            case NEWS_SPIKE -> { dailyVol = 0.004; vix = 22.0; }
            case LOW_LIQUIDITY -> { dailyVol = 0.0015; lowLiq = true; }
            default -> {}
        }
        price = price * (1 + gap);

        LocalTime t = LocalTime.of(9, 15);
        for (int i = 0; i < 25; i++) {
            double r;
            if (sc == Scenario.SUDDEN_REVERSAL) {
                // First 10 bars down, then 10 bars sharp up, settle 5
                if (i < 10) r = -dailyVol;
                else if (i < 20) r = dailyVol * 1.4;
                else r = rng.nextGaussian() * 0.001;
            } else if (sc == Scenario.NEWS_SPIKE) {
                // Spike at bar 8, retrace by bar 14
                if (i == 8) r = 0.006;
                else if (i >= 9 && i <= 14) r = -0.0015;
                else r = rng.nextGaussian() * 0.0015;
            } else if (sc == Scenario.SIDEWAYS) {
                // Mean reversion around opening price
                double deviation = (price - startPrice) / startPrice;
                r = -deviation * 0.4 + rng.nextGaussian() * dailyVol;
            } else {
                r = rng.nextGaussian() * dailyVol + drift;
            }
            double newPrice = price * (1 + r);
            double intrabar = lowLiq ? 0.0014 : 0.0008;
            double high = Math.max(price, newPrice) * (1 + Math.abs(rng.nextGaussian()) * intrabar);
            double low  = Math.min(price, newPrice) * (1 - Math.abs(rng.nextGaussian()) * intrabar);
            long vol = lowLiq ? (40000 + (long)(rng.nextDouble() * 20000))
                              : (80000 + (long)(rng.nextDouble() * 60000));
            LocalDateTime ts = LocalDateTime.of(date, t);
            bars.add(new Bar(ts, price, high, low, newPrice, vol));
            price = newPrice;
            t = t.plusMinutes(15);
        }
        return new ScenarioData(sc, bars, vix, lowLiq);
    }
}
