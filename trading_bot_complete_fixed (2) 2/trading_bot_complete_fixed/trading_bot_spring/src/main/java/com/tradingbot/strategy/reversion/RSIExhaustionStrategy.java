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

// DISABLED: 33% win rate, net loser on NIFTY after fees. Re-enable with
// trading.enable-reversion=true once you have data showing positive expectancy.
@Component
@ConditionalOnProperty(name = "trading.enable-reversion", havingValue = "true", matchIfMissing = false)
public class RSIExhaustionStrategy extends BaseStrategy {

    private static final double OVERSOLD   = 30.0;
    private static final double OVERBOUGHT = 70.0;
    private static final int    RSI_PERIOD = 14;

    @Override public String getName() { return "rsi_exhaustion"; }

    @Override
    public List<MarketRegime> compatibleRegimes() {
        return List.of(MarketRegime.RANGE_BOUND, MarketRegime.VOLATILE);
    }

    @Override
    public Optional<TradeSignal> generateSignal(String symbol, OHLCVBar[] bars,
                                                MarketRegime regime, Object... extra) {
        if (!isRegimeCompatible(regime) || bars.length < RSI_PERIOD + 5) return Optional.empty();

        double[] close = closes(bars);
        double[] rsi   = TechnicalIndicators.rsi(close, RSI_PERIOD);
        double   atr   = atr(bars, 14);
        int      n     = bars.length;

        double currRsi = TechnicalIndicators.last(rsi);
        double prevRsi = TechnicalIndicators.prev(rsi);
        double current = close[n - 1];

        if (currRsi < OVERSOLD && currRsi > prevRsi) {
            double conf = Math.min(0.80, 0.62 + (OVERSOLD - currRsi) / 100.0);
            TradeSignal sig = buildSignal(symbol, TradeDirection.LONG,
                    current, current - 1.5 * atr,
                    current + 2 * atr, current + 3.5 * atr,
                    atr, conf, regime, "15m",
                    Map.of("rsi", currRsi, "rsi_prev", prevRsi));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        if (currRsi > OVERBOUGHT && currRsi < prevRsi) {
            double conf = Math.min(0.80, 0.62 + (currRsi - OVERBOUGHT) / 100.0);
            TradeSignal sig = buildSignal(symbol, TradeDirection.SHORT,
                    current, current + 1.5 * atr,
                    current - 2 * atr, current - 3.5 * atr,
                    atr, conf, regime, "15m",
                    Map.of("rsi", currRsi, "rsi_prev", prevRsi));
            return sig.isValid(0.60, 2.0) ? Optional.of(sig) : Optional.empty();
        }
        return Optional.empty();
    }
}
