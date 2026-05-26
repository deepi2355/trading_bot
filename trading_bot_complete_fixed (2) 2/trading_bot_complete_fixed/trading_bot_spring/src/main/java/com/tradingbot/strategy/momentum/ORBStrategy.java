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

/** Opening Range Breakout — first 3 bars (15-min range). */
@Component
public class ORBStrategy extends BaseStrategy {

    private static final int ORB_BARS = 3;

    @Override public String getName() { return "orb"; }

    @Override
    public List<MarketRegime> compatibleRegimes() {
        return List.of(MarketRegime.TRENDING_BULLISH, MarketRegime.TRENDING_BEARISH,
                       MarketRegime.RANGE_BOUND);
    }

    @Override
    public Optional<TradeSignal> generateSignal(String symbol, OHLCVBar[] bars,
                                                MarketRegime regime, Object... extra) {
        if (!isRegimeCompatible(regime) || bars.length < ORB_BARS + 3) return Optional.empty();

        double[] highArr = highs(bars);
        double[] lowArr  = lows(bars);
        double[] closeArr = closes(bars);
        int n = bars.length;

        double orbHigh = max(highArr, 0, ORB_BARS);
        double orbLow  = min(lowArr,  0, ORB_BARS);
        double orbWidth = orbHigh - orbLow;
        double current  = closeArr[n - 1];
        double atr      = atr(bars, 14);

        if (orbWidth <= 0) return Optional.empty();

        if (current > orbHigh * 1.001 && regime != MarketRegime.TRENDING_BEARISH) {
            double conf = orbWidth / (atr + 1e-10) < 1.5 ? 0.70 : 0.62;
            TradeSignal sig = buildSignal(symbol, TradeDirection.LONG,
                    current, orbHigh - orbWidth * 0.5,
                    current + orbWidth * 1.5, current + orbWidth * 3.0,
                    atr, conf, regime, "15m",
                    Map.of("orb_high", orbHigh, "orb_low", orbLow, "orb_width", orbWidth));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        if (current < orbLow * 0.999 && regime != MarketRegime.TRENDING_BULLISH) {
            double conf = orbWidth / (atr + 1e-10) < 1.5 ? 0.70 : 0.62;
            TradeSignal sig = buildSignal(symbol, TradeDirection.SHORT,
                    current, orbLow + orbWidth * 0.5,
                    current - orbWidth * 1.5, current - orbWidth * 3.0,
                    atr, conf, regime, "15m",
                    Map.of("orb_high", orbHigh, "orb_low", orbLow, "orb_width", orbWidth));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        return Optional.empty();
    }
}
