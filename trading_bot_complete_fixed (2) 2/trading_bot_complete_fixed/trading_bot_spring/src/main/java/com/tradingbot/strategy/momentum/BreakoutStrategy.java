package com.tradingbot.strategy.momentum;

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
public class BreakoutStrategy extends BaseStrategy {

    private static final int LOOKBACK = 20;

    @Override public String getName() { return "breakout"; }

    @Override
    public List<MarketRegime> compatibleRegimes() {
        return List.of(MarketRegime.TRENDING_BULLISH, MarketRegime.TRENDING_BEARISH);
    }

    @Override
    public Optional<TradeSignal> generateSignal(String symbol, OHLCVBar[] bars,
                                                MarketRegime regime, Object... extra) {
        if (!isRegimeCompatible(regime) || bars.length < LOOKBACK + 2) return Optional.empty();

        double[] close  = closes(bars);
        double[] high   = highs(bars);
        double[] low    = lows(bars);
        long[]   volume = volumes(bars);

        int n          = bars.length;
        double res     = max(high,  n - LOOKBACK - 1, n - 1);
        double sup     = min(low,   n - LOOKBACK - 1, n - 1);
        double current = close[n - 1];
        double atr     = atr(bars, 14);

        long avgVol = 0;
        for (int i = n - 21; i < n - 1; i++) avgVol += volume[i];
        avgVol /= 20;
        double volSurge = avgVol > 0 ? (double) volume[n - 1] / avgVol : 1.0;

        if (current > res * 1.002) {
            double conf = Math.min(0.85, 0.60 + Math.min(0.20, (volSurge - 1) * 0.05));
            TradeSignal sig = buildSignal(symbol, TradeDirection.LONG,
                    current, Math.max(res - atr, current - 2 * atr),
                    current + 2 * atr, current + 4 * atr,
                    atr, conf, regime, "15m",
                    Map.of("breakout_level", res, "vol_surge", volSurge));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        if (current < sup * 0.998) {
            double conf = Math.min(0.85, 0.60 + Math.min(0.20, (volSurge - 1) * 0.05));
            TradeSignal sig = buildSignal(symbol, TradeDirection.SHORT,
                    current, Math.min(sup + atr, current + 2 * atr),
                    current - 2 * atr, current - 4 * atr,
                    atr, conf, regime, "15m",
                    Map.of("breakout_level", sup, "vol_surge", volSurge));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        return Optional.empty();
    }
}
