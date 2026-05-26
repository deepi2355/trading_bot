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
public class FairValueGapStrategy extends BaseStrategy {

    @Override public String getName() { return "fair_value_gap"; }

    @Override
    public List<MarketRegime> compatibleRegimes() { return List.of(); } // all

    @Override
    public Optional<TradeSignal> generateSignal(String symbol, OHLCVBar[] bars,
                                                MarketRegime regime, Object... extra) {
        if (bars.length < 6) return Optional.empty();

        double[] high  = highs(bars);
        double[] low   = lows(bars);
        double[] close = closes(bars);
        double   atr   = atr(bars, 14);
        int      n     = bars.length;

        // Scan last 15 bars for unfilled FVGs
        for (int i = n - 4; i >= Math.max(0, n - 15); i--) {
            if (i + 2 >= n) continue;

            // Bullish FVG: high[i] < low[i+2]
            if (high[i] < low[i + 2] && regime != MarketRegime.TRENDING_BEARISH) {
                double fvgLow  = high[i];
                double fvgHigh = low[i + 2];
                double curr    = close[n - 1];
                if (curr >= fvgLow && curr <= fvgHigh) {
                    TradeSignal sig = buildSignal(symbol, TradeDirection.LONG,
                            curr, fvgLow - 0.3 * atr,
                            curr + 2 * atr, curr + 4 * atr,
                            atr, 0.66, regime, "15m",
                            Map.of("fvg_high", fvgHigh, "fvg_low", fvgLow, "type", "bullish"));
                    return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
                }
            }
            // Bearish FVG: low[i] > high[i+2]
            if (low[i] > high[i + 2] && regime != MarketRegime.TRENDING_BULLISH) {
                double fvgLow  = high[i + 2];
                double fvgHigh = low[i];
                double curr    = close[n - 1];
                if (curr >= fvgLow && curr <= fvgHigh) {
                    TradeSignal sig = buildSignal(symbol, TradeDirection.SHORT,
                            curr, fvgHigh + 0.3 * atr,
                            curr - 2 * atr, curr - 4 * atr,
                            atr, 0.66, regime, "15m",
                            Map.of("fvg_high", fvgHigh, "fvg_low", fvgLow, "type", "bearish"));
                    return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
                }
            }
        }
        return Optional.empty();
    }
}
