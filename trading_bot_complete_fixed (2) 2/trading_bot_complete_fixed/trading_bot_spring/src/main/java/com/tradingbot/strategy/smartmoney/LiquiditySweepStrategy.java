package com.tradingbot.strategy.smartmoney;

import com.tradingbot.model.dto.OHLCVBar;
import com.tradingbot.model.dto.TradeSignal;
import com.tradingbot.model.enums.MarketRegime;
import com.tradingbot.model.enums.TradeDirection;
import com.tradingbot.strategy.BaseStrategy;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class LiquiditySweepStrategy extends BaseStrategy {

    private static final int    LOOKBACK  = 20;
    private static final double THRESHOLD = 0.002;

    @Override public String getName() { return "liquidity_sweep"; }

    @Override
    public List<MarketRegime> compatibleRegimes() { return List.of(); } // all regimes

    @Override
    public Optional<TradeSignal> generateSignal(String symbol, OHLCVBar[] bars,
                                                MarketRegime regime, Object... extra) {
        if (bars.length < LOOKBACK + 3) return Optional.empty();

        double[] high  = highs(bars);
        double[] low   = lows(bars);
        double[] close = closes(bars);
        double   atr   = atr(bars, 14);
        int      n     = bars.length;

        // Collect prior highs/lows
        double   maxHigh   = max(high, n - LOOKBACK - 1, n - 1);
        double   minLow    = min(low,  n - LOOKBACK - 1, n - 1);
        int      equalHighs = 0, equalLows = 0;
        for (int i = n - LOOKBACK - 1; i < n - 1; i++) {
            if (Math.abs(high[i] - maxHigh) / (maxHigh + 1e-10) < THRESHOLD) equalHighs++;
            if (Math.abs(low[i]  - minLow)  / (minLow  + 1e-10) < THRESHOLD) equalLows++;
        }

        double currHigh  = high[n - 1];
        double currLow   = low[n - 1];
        double currClose = close[n - 1];

        // Sweep of equal highs → short after rejection
        if (currHigh > maxHigh * (1 + THRESHOLD) && currClose < maxHigh && equalHighs >= 2) {
            double conf = Math.min(0.85, 0.65 + equalHighs * 0.02);
            TradeSignal sig = buildSignal(symbol, TradeDirection.SHORT,
                    currClose, currHigh + 0.5 * atr,
                    currClose - 2 * atr, currClose - 4 * atr,
                    atr, conf, regime, "15m",
                    Map.of("sweep_level", maxHigh, "equal_count", equalHighs));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        // Sweep of equal lows → long after rejection
        if (currLow < minLow * (1 - THRESHOLD) && currClose > minLow && equalLows >= 2) {
            double conf = Math.min(0.85, 0.65 + equalLows * 0.02);
            TradeSignal sig = buildSignal(symbol, TradeDirection.LONG,
                    currClose, currLow - 0.5 * atr,
                    currClose + 2 * atr, currClose + 4 * atr,
                    atr, conf, regime, "15m",
                    Map.of("sweep_level", minLow, "equal_count", equalLows));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        return Optional.empty();
    }
}
