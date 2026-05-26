package com.tradingbot.strategy.reversion;

import com.tradingbot.indicator.TechnicalIndicators;
import com.tradingbot.model.dto.OHLCVBar;
import com.tradingbot.model.dto.TradeSignal;
import com.tradingbot.model.enums.MarketRegime;
import com.tradingbot.model.enums.TradeDirection;
import com.tradingbot.strategy.BaseStrategy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

// DISABLED: 36% win rate, net loser on NIFTY after fees. Re-enable with
// trading.enable-reversion=true once you have data showing positive expectancy.
@Component
@ConditionalOnProperty(name = "trading.enable-reversion", havingValue = "true", matchIfMissing = false)
public class BollingerReversionStrategy extends BaseStrategy {

    @Override public String getName() { return "bollinger_reversion"; }

    @Override
    public List<MarketRegime> compatibleRegimes() {
        return List.of(MarketRegime.RANGE_BOUND);
    }

    @Override
    public Optional<TradeSignal> generateSignal(String symbol, OHLCVBar[] bars,
                                                MarketRegime regime, Object... extra) {
        if (!isRegimeCompatible(regime) || bars.length < 22) return Optional.empty();

        double[] close = closes(bars);
        double[][] bb  = TechnicalIndicators.bollingerBands(close, 20, 2.0);
        double[] lower = bb[0], mid = bb[1], upper = bb[2];
        double atr     = atr(bars, 14);
        int n = close.length;

        double currClose = close[n - 1];
        double prevClose = close[n - 2];
        double bbWidth   = upper[upper.length - 1] - lower[lower.length - 1];
        double midLast   = mid[mid.length - 1];
        boolean squeezed = midLast > 0 && bbWidth / midLast < 0.03;

        if (prevClose < lower[lower.length - 2] && currClose > lower[lower.length - 1] && squeezed) {
            TradeSignal sig = buildSignal(symbol, TradeDirection.LONG,
                    currClose, lower[lower.length - 1] - 0.5 * atr,
                    midLast, upper[upper.length - 1],
                    atr, 0.68, regime, "15m",
                    Map.of("bb_upper", upper[upper.length - 1],
                           "bb_lower", lower[lower.length - 1],
                           "bb_mid", midLast));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        if (prevClose > upper[upper.length - 2] && currClose < upper[upper.length - 1] && squeezed) {
            TradeSignal sig = buildSignal(symbol, TradeDirection.SHORT,
                    currClose, upper[upper.length - 1] + 0.5 * atr,
                    midLast, lower[lower.length - 1],
                    atr, 0.68, regime, "15m",
                    Map.of("bb_upper", upper[upper.length - 1],
                           "bb_lower", lower[lower.length - 1],
                           "bb_mid", midLast));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        return Optional.empty();
    }
}
