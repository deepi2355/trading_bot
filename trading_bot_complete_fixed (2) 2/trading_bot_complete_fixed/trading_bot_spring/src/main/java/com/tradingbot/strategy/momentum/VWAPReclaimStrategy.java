package com.tradingbot.strategy.momentum;

import com.tradingbot.indicator.TechnicalIndicators;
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
public class VWAPReclaimStrategy extends BaseStrategy {

    @Override public String getName() { return "vwap_reclaim"; }

    @Override
    public List<MarketRegime> compatibleRegimes() {
        return List.of(MarketRegime.TRENDING_BULLISH, MarketRegime.TRENDING_BEARISH,
                       MarketRegime.RANGE_BOUND);
    }

    @Override
    public Optional<TradeSignal> generateSignal(String symbol, OHLCVBar[] bars,
                                                MarketRegime regime, Object... extra) {
        if (!isRegimeCompatible(regime) || bars.length < 30) return Optional.empty();

        double[] close  = closes(bars);
        double[] high   = highs(bars);
        double[] low    = lows(bars);
        long[]   volume = volumes(bars);
        int n = bars.length;

        double[] vwap = TechnicalIndicators.vwap(high, low, close, volume);
        double atr    = atr(bars, 14);

        double current   = close[n - 1];
        double prev      = close[n - 2];
        double vwapNow   = vwap[n - 1];
        double vwapPrev  = vwap[n - 2];

        // Cross above VWAP
        if (prev < vwapPrev && current > vwapNow) {
            double conf = regime == MarketRegime.TRENDING_BULLISH ? 0.68 : 0.62;
            TradeSignal sig = buildSignal(symbol, TradeDirection.LONG,
                    current, vwapNow - 0.5 * atr,
                    current + 2 * atr, current + 4 * atr,
                    atr, conf, regime, "5m", Map.of("vwap", vwapNow));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        // Cross below VWAP
        if (prev > vwapPrev && current < vwapNow) {
            double conf = regime == MarketRegime.TRENDING_BEARISH ? 0.68 : 0.62;
            TradeSignal sig = buildSignal(symbol, TradeDirection.SHORT,
                    current, vwapNow + 0.5 * atr,
                    current - 2 * atr, current - 4 * atr,
                    atr, conf, regime, "5m", Map.of("vwap", vwapNow));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        return Optional.empty();
    }
}
