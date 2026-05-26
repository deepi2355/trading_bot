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

/**
 * Trend Continuation Strategy
 *
 * Logic: Enters on pullbacks to EMA-20 in a strongly trending market.
 * Requires EMA-20 > EMA-50 alignment (bullish) or inverted (bearish),
 * ADX > 25 for trend confirmation, and RSI in the continuation zone.
 * This avoids chasing breakouts by entering at value on pullbacks.
 */
@Component
public class TrendContinuationStrategy extends BaseStrategy {

    @Override public String getName() { return "TrendContinuationStrategy"; }

    @Override
    public List<MarketRegime> compatibleRegimes() {
        return List.of(MarketRegime.TRENDING_BULLISH, MarketRegime.TRENDING_BEARISH);
    }

    @Override
    public Optional<TradeSignal> generateSignal(
            String symbol, OHLCVBar[] bars, MarketRegime regime, Object... extra) {

        if (!isRegimeCompatible(regime) || bars.length < 55) return Optional.empty();

        double[] closes = closes(bars);
        double[] highs  = highs(bars);
        double[] lows   = lows(bars);
        int n = bars.length;

        double[] ema20 = TechnicalIndicators.ema(closes, 20);
        double[] ema50 = TechnicalIndicators.ema(closes, 50);
        double[] rsi   = TechnicalIndicators.rsi(closes, 14);
        double   atr   = atr(bars, 14);
        double   adx   = TechnicalIndicators.latestAdx(highs, lows, closes, 14);

        if (adx < 25) return Optional.empty(); // Trend not strong enough

        double currClose  = closes[n - 1];
        double prevClose  = closes[n - 2];
        double currEma20  = ema20[n - 1];
        double prevEma20  = ema20[n - 2];
        double currEma50  = ema50[n - 1];
        double currRsi    = rsi[n - 1];

        // ── Bullish continuation: EMA20 > EMA50, price pulling back to EMA20 then bouncing
        if (regime == MarketRegime.TRENDING_BULLISH
                && currEma20 > currEma50
                && prevClose < prevEma20 * 1.003        // was near/below EMA20
                && currClose > currEma20                 // now above EMA20 (bounce confirmed)
                && currRsi > 45 && currRsi < 68          // mid-range RSI, not overbought
                && currClose > closes[n - 3]) {          // price making progress

            double conf = Math.min(0.88, 0.65 + (adx - 25) / 150.0);
            double sl   = Math.min(currEma20 - 0.5 * atr, currClose - 1.8 * atr);
            double t1   = currClose + 2.0 * atr;
            double t2   = currClose + 4.0 * atr;

            TradeSignal sig = buildSignal(symbol, TradeDirection.LONG,
                    currClose, sl, t1, t2, atr, conf, regime, "15m",
                    Map.of("ema20", currEma20, "ema50", currEma50, "adx", adx, "rsi", currRsi));
            return sig.isValid(0.62, 2.0) ? Optional.of(sig) : Optional.empty();
        }

        // ── Bearish continuation: EMA20 < EMA50, price bouncing up to EMA20 then rejecting
        if (regime == MarketRegime.TRENDING_BEARISH
                && currEma20 < currEma50
                && prevClose > prevEma20 * 0.997        // was near/above EMA20
                && currClose < currEma20                 // now below EMA20 (rejection confirmed)
                && currRsi < 55 && currRsi > 32          // mid-range RSI, not oversold
                && currClose < closes[n - 3]) {          // price losing ground

            double conf = Math.min(0.88, 0.65 + (adx - 25) / 150.0);
            double sl   = Math.max(currEma20 + 0.5 * atr, currClose + 1.8 * atr);
            double t1   = currClose - 2.0 * atr;
            double t2   = currClose - 4.0 * atr;

            TradeSignal sig = buildSignal(symbol, TradeDirection.SHORT,
                    currClose, sl, t1, t2, atr, conf, regime, "15m",
                    Map.of("ema20", currEma20, "ema50", currEma50, "adx", adx, "rsi", currRsi));
            return sig.isValid(0.62, 2.0) ? Optional.of(sig) : Optional.empty();
        }

        return Optional.empty();
    }
}
