package com.tradingbot.strategy.smartmoney;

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
 * Order Block Strategy (Smart Money Concept)
 *
 * Order blocks represent areas of institutional supply/demand.
 *
 * Bullish Order Block:
 *   - A large bearish candle (close < open, body > 1.0×ATR) followed by a strong bullish move
 *     (next 3 bars take out the prior swing high). Price returning to that bearish candle's
 *     open-to-close zone → institutional demand, take LONG.
 *
 * Bearish Order Block:
 *   - A large bullish candle followed by a strong bearish move. Price returning to that bullish
 *     candle's zone → institutional supply, take SHORT.
 *
 * Compatible with ALL regimes (SMC works in any market condition).
 */
@Component
public class OrderBlockStrategy extends BaseStrategy {

    private static final int   LOOKBACK   = 25;
    private static final double MIN_BODY_MULT = 1.0; // minimum body size vs ATR

    @Override public String getName() { return "OrderBlockStrategy"; }

    @Override
    public List<MarketRegime> compatibleRegimes() {
        return List.of(); // all regimes
    }

    @Override
    public Optional<TradeSignal> generateSignal(
            String symbol, OHLCVBar[] bars, MarketRegime regime, Object... extra) {

        if (bars.length < LOOKBACK + 5) return Optional.empty();

        double[] opens  = OHLCVBar.opens(bars);
        double[] closes = closes(bars);
        double[] highs  = highs(bars);
        double[] lows   = lows(bars);
        int n   = bars.length;
        double atr = atr(bars, 14);
        double currClose = closes[n - 1];

        // ── Scan for bullish order blocks (bearish candle before upward impulse) ──
        for (int i = n - LOOKBACK; i < n - 4; i++) {
            double body = opens[i] - closes[i]; // positive = bearish candle
            if (body < MIN_BODY_MULT * atr) continue; // not a large enough bearish candle

            double obHigh = opens[i];   // top of bullish OB = bearish candle open
            double obLow  = closes[i];  // bottom = bearish candle close

            // Verify impulse: next 3 bars must push significantly higher
            double impulseHigh = highs[i + 1];
            for (int j = i + 2; j <= i + 3; j++) impulseHigh = Math.max(impulseHigh, highs[j]);
            if (impulseHigh < obHigh + 1.5 * atr) continue; // impulse not strong enough

            // Check if current price is inside the OB zone (price has returned)
            if (currClose >= obLow && currClose <= obHigh) {
                // Make sure OB hasn't been violated (candle low didn't break OB low)
                boolean violated = false;
                for (int k = i + 1; k < n - 1; k++) {
                    if (lows[k] < obLow - 0.1 * atr) { violated = true; break; }
                }
                if (violated) continue;

                // Confirm bullish intent: current bar is green or near OB low
                boolean confirmBullish = closes[n - 1] > closes[n - 2]
                        || currClose < obLow + 0.3 * (obHigh - obLow);

                if (!confirmBullish) continue;

                double conf  = Math.min(0.84, 0.67 + (body / atr - 1.0) * 0.04);
                double sl    = obLow - 0.3 * atr;
                double t1    = currClose + 2.0 * atr;
                double t2    = currClose + 4.0 * atr;

                TradeSignal sig = buildSignal(symbol, TradeDirection.LONG,
                        currClose, sl, t1, t2, atr, conf, regime, "15m",
                        Map.of("ob_high", obHigh, "ob_low", obLow, "ob_age_bars", n - 1 - i));
                if (sig.isValid(0.63, 2.0)) return Optional.of(sig);
            }
        }

        // ── Scan for bearish order blocks (bullish candle before downward impulse) ──
        for (int i = n - LOOKBACK; i < n - 4; i++) {
            double body = closes[i] - opens[i]; // positive = bullish candle
            if (body < MIN_BODY_MULT * atr) continue;

            double obHigh = closes[i]; // top of bearish OB = bullish candle close
            double obLow  = opens[i];  // bottom = bullish candle open

            // Verify impulse downward
            double impulseLow = lows[i + 1];
            for (int j = i + 2; j <= i + 3; j++) impulseLow = Math.min(impulseLow, lows[j]);
            if (impulseLow > obLow - 1.5 * atr) continue;

            // Check if current price is inside the OB zone
            if (currClose >= obLow && currClose <= obHigh) {
                boolean violated = false;
                for (int k = i + 1; k < n - 1; k++) {
                    if (highs[k] > obHigh + 0.1 * atr) { violated = true; break; }
                }
                if (violated) continue;

                boolean confirmBearish = closes[n - 1] < closes[n - 2]
                        || currClose > obHigh - 0.3 * (obHigh - obLow);
                if (!confirmBearish) continue;

                double conf = Math.min(0.84, 0.67 + (body / atr - 1.0) * 0.04);
                double sl   = obHigh + 0.3 * atr;
                double t1   = currClose - 2.0 * atr;
                double t2   = currClose - 4.0 * atr;

                TradeSignal sig = buildSignal(symbol, TradeDirection.SHORT,
                        currClose, sl, t1, t2, atr, conf, regime, "15m",
                        Map.of("ob_high", obHigh, "ob_low", obLow, "ob_age_bars", n - 1 - i));
                if (sig.isValid(0.63, 2.0)) return Optional.of(sig);
            }
        }

        return Optional.empty();
    }
}
