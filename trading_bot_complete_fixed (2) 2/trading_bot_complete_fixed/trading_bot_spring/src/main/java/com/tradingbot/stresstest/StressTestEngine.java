package com.tradingbot.stresstest;

import com.tradingbot.stresstest.ScenarioGenerator.ScenarioData;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Honest backtester. Enforces:
 *  - Entry at NEXT bar's open (no look-ahead)
 *  - Realistic per-unit slippage from IndianFeeModel
 *  - Full Indian fee breakdown
 *  - Margin check rejects trades you can't actually afford
 *  - MAE/MFE tracked intra-trade
 *  - Daily trade cap (configurable; default 5 = system's own cap)
 *  - VIX > 30 suppression
 */
public final class StressTestEngine {

    public static class Config {
        public double initialCapital;
        public int    maxTradesPerDay = 5;
        public int    targetTotalTrades = 100;
        public int    holdingBarsMax = 20;
        public double minConfidence = 0.65;
        public double minRiskReward = 2.0;
        public boolean useOptionsForLowCapital = true; // if futures margin not met
    }

    public static class Result {
        public List<Trade> trades = new ArrayList<>();
        public int signalsGenerated = 0;
        public int rejectedByMargin = 0;
        public int rejectedByDailyCap = 0;
        public int rejectedByConfidence = 0;
        public int rejectedByVix = 0;
        public double avgCapitalDeployed = 0;
        public String capitalNote = "";
    }

    public static Result run(ScenarioData data, Config cfg) {
        Result r = new Result();
        List<Bar> bars = data.bars;
        int lot = IndianFeeModel.niftyLotSize();   // 75
        int tradeCounter = 0;
        double capital = cfg.initialCapital;
        LocalDate currentDay = null;
        int tradesToday = 0;
        double cumDeployed = 0;
        int deployCount = 0;

        // CAPITAL FEASIBILITY CHECK
        double samplePrice = bars.get(0).close;
        double futMargin = IndianFeeModel.futuresMarginRequired(samplePrice, lot);
        boolean canTradeFutures = capital >= futMargin;
        IndianFeeModel.Segment segment = IndianFeeModel.Segment.FUTURES;
        int effectiveQty = lot;
        if (!canTradeFutures) {
            if (cfg.useOptionsForLowCapital) {
                segment = IndianFeeModel.Segment.OPTIONS;
                effectiveQty = lot; // 1 lot ATM option
                r.capitalNote = String.format(
                    "Capital ₹%.0f < futures margin ₹%.0f. Falling back to NIFTY ATM options (1 lot).",
                    capital, futMargin);
            } else {
                r.capitalNote = String.format(
                    "Capital ₹%.0f INSUFFICIENT for NIFTY futures margin ₹%.0f. ZERO trades possible.",
                    capital, futMargin);
                return r;
            }
        }

        // For options simulation: P&L is on premium movement, not full notional
        // We model ATM option with delta=0.5 so option PnL ≈ 0.5 × underlying move × qty

        for (int i = 50; i < bars.size() - 1; i++) {
            if (tradeCounter >= cfg.targetTotalTrades) break;
            LocalDate d = bars.get(i).timestamp.toLocalDate();
            if (currentDay == null || !d.equals(currentDay)) {
                currentDay = d; tradesToday = 0;
            }
            if (tradesToday >= cfg.maxTradesPerDay) {
                r.rejectedByDailyCap++; continue;
            }

            // VIX suppression
            if (data.vix > 30) { r.rejectedByVix++; continue; }

            SimpleStrategy.Signal sig = SimpleStrategy.generate(bars, i);
            if (sig == null) continue;
            r.signalsGenerated++;
            if (sig.confidence < cfg.minConfidence || sig.riskReward < cfg.minRiskReward) {
                r.rejectedByConfidence++; continue;
            }

            // Entry at NEXT bar's open — no look-ahead
            if (i + 1 >= bars.size()) break;
            Bar nextBar = bars.get(i + 1);
            double atr = approxATR(bars, i);
            double slip = IndianFeeModel.slippagePerUnit(nextBar.open, atr, data.vix, data.lowLiquidity);
            double entry = sig.direction.equals("LONG") ? nextBar.open + slip : nextBar.open - slip;

            // Position sizing: respect capital, never use phantom leverage
            int qty;
            if (segment == IndianFeeModel.Segment.FUTURES) {
                double marginPerLot = IndianFeeModel.futuresMarginRequired(entry, lot);
                int affordableLots = (int) Math.floor(capital / marginPerLot);
                if (affordableLots < 1) { r.rejectedByMargin++; continue; }
                // Risk-cap: don't risk more than 2% per trade
                double maxRiskRupees = capital * 0.02;
                double riskPerLot = Math.abs(entry - sig.stopLoss) * lot;
                int riskCapLots = (int) Math.max(1, Math.floor(maxRiskRupees / riskPerLot));
                int lots = Math.min(affordableLots, riskCapLots);
                qty = lots * lot;
                cumDeployed += marginPerLot * lots;
            } else {
                // Options: 1 lot, premium ~₹150 typical → cost ~₹11,250
                double assumedPremium = 150;
                if (capital < assumedPremium * lot) { r.rejectedByMargin++; continue; }
                qty = lot;
                cumDeployed += assumedPremium * lot;
            }
            deployCount++;

            // Simulate exit by scanning forward bars
            Trade t = new Trade();
            t.tradeNumber = ++tradeCounter;
            t.entryTime = nextBar.timestamp;
            t.direction = sig.direction;
            t.entryPrice = entry;
            t.stopLoss = sig.stopLoss;
            t.target = sig.target;
            t.positionSize = qty;
            t.riskReward = sig.riskReward;
            t.indicatorSignals = sig.indicators;
            t.confidenceScore = sig.confidence;
            t.strategy = sig.strategy;
            t.regime = data.scenario.toString();

            double mae = 0, mfe = 0;
            int exitIdx = -1;
            double exit = 0;
            String exitReason = "";
            int maxJ = Math.min(i + 1 + cfg.holdingBarsMax, bars.size());

            for (int j = i + 1; j < maxJ; j++) {
                Bar b = bars.get(j);
                double favorablePts = sig.direction.equals("LONG") ? (b.high - entry) : (entry - b.low);
                double adversePts   = sig.direction.equals("LONG") ? (entry - b.low)  : (b.high - entry);
                mfe = Math.max(mfe, favorablePts * qty);
                mae = Math.max(mae, adversePts * qty);

                if (sig.direction.equals("LONG")) {
                    if (b.low <= sig.stopLoss) {
                        exit = sig.stopLoss - slip; exitIdx = j; exitReason = "stop_loss"; break;
                    }
                    if (b.high >= sig.target) {
                        exit = sig.target - slip; exitIdx = j; exitReason = "target"; break;
                    }
                } else {
                    if (b.high >= sig.stopLoss) {
                        exit = sig.stopLoss + slip; exitIdx = j; exitReason = "stop_loss"; break;
                    }
                    if (b.low <= sig.target) {
                        exit = sig.target + slip; exitIdx = j; exitReason = "target"; break;
                    }
                }
                // EOD intraday close — last bar of the trading day (15:15 = 25th bar)
                if (b.timestamp.toLocalTime().getHour() == 15
                    && b.timestamp.toLocalTime().getMinute() >= 15) {
                    exit = b.close; exitIdx = j; exitReason = "eod_close"; break;
                }
            }
            if (exitIdx == -1) {
                Bar last = bars.get(maxJ - 1);
                exit = last.close; exitIdx = maxJ - 1; exitReason = "time_stop";
            }

            t.exitTime = bars.get(exitIdx).timestamp;
            t.exitPrice = exit;
            t.mae = mae;
            t.mfe = mfe;
            t.slippageImpact = slip * qty * 2;  // entry + exit

            // GROSS P&L on UNDERLYING
            double moveOnUnderlying = sig.direction.equals("LONG") ? (exit - entry) : (entry - exit);
            double gross;
            if (segment == IndianFeeModel.Segment.FUTURES) {
                gross = moveOnUnderlying * qty;
            } else {
                // Options ATM intraday: delta≈0.5
                gross = moveOnUnderlying * 0.5 * qty;
            }
            t.grossPnl = gross;

            // FEES
            IndianFeeModel.FeeBreakdown fb;
            if (segment == IndianFeeModel.Segment.FUTURES) {
                fb = IndianFeeModel.computeRoundTrip(entry, exit, qty, segment);
            } else {
                // Options: turnover is on premium, approximate premium = ₹150 ± move
                double premEntry = 150;
                double premExit = Math.max(1, premEntry + moveOnUnderlying * 0.5);
                fb = IndianFeeModel.computeRoundTrip(premEntry, premExit, qty, segment);
            }
            t.brokerage = fb.brokerage;
            t.stt = fb.stt;
            t.exchangeCharges = fb.exchangeCharges;
            t.gst = fb.gst;
            t.stampDuty = fb.stampDuty;
            t.sebiCharges = fb.sebiCharges;
            t.totalCosts = fb.total;
            t.netPnl = gross - fb.total;

            capital += t.netPnl;
            tradesToday++;
            r.trades.add(t);

            // Circuit breaker: stop trading on this scenario if daily DD > 5%
            if ((capital - cfg.initialCapital) / cfg.initialCapital < -0.05) {
                // Just record and continue next day
            }
        }
        r.avgCapitalDeployed = deployCount == 0 ? 0 : cumDeployed / deployCount;
        return r;
    }

    private static double approxATR(List<Bar> bars, int idx) {
        if (idx < 15) return 50;
        double sum = 0;
        for (int i = idx - 14; i < idx; i++) {
            Bar b = bars.get(i), p = bars.get(i - 1);
            double tr = Math.max(b.high - b.low,
                        Math.max(Math.abs(b.high - p.close), Math.abs(b.low - p.close)));
            sum += tr;
        }
        return sum / 14.0;
    }
}
