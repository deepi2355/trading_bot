package com.tradingbot.strategy;

import com.tradingbot.model.dto.OHLCVBar;
import com.tradingbot.model.dto.TradeSignal;
import com.tradingbot.model.enums.MarketRegime;
import com.tradingbot.indicator.TechnicalIndicators;

import java.util.List;
import java.util.Optional;

public abstract class BaseStrategy {

    public abstract String getName();
    public abstract List<MarketRegime> compatibleRegimes();

    public abstract Optional<TradeSignal> generateSignal(
            String symbol, OHLCVBar[] bars, MarketRegime regime, Object... extra);

    public boolean isRegimeCompatible(MarketRegime regime) {
        List<MarketRegime> list = compatibleRegimes();
        return list.isEmpty() || list.contains(regime);
    }

    protected double atr(OHLCVBar[] bars, int period) {
        return TechnicalIndicators.latestAtr(
                OHLCVBar.highs(bars), OHLCVBar.lows(bars), OHLCVBar.closes(bars), period);
    }

    protected double[] closes(OHLCVBar[] bars)  { return OHLCVBar.closes(bars); }
    protected double[] highs(OHLCVBar[] bars)   { return OHLCVBar.highs(bars);  }
    protected double[] lows(OHLCVBar[] bars)    { return OHLCVBar.lows(bars);   }
    protected long[]   volumes(OHLCVBar[] bars) { return OHLCVBar.volumes(bars);}

    protected double max(double[] arr, int from, int to) {
        double m = arr[from];
        for (int i = from + 1; i < to; i++) if (arr[i] > m) m = arr[i];
        return m;
    }

    protected double min(double[] arr, int from, int to) {
        double m = arr[from];
        for (int i = from + 1; i < to; i++) if (arr[i] < m) m = arr[i];
        return m;
    }

    protected TradeSignal buildSignal(
            String symbol, com.tradingbot.model.enums.TradeDirection dir,
            double entry, double sl, double t1, double t2,
            double atr, double confidence, MarketRegime regime,
            String timeframe, java.util.Map<String, Object> meta) {

        TradeSignal sig = TradeSignal.builder()
                .symbol(symbol).direction(dir).strategyName(getName())
                .confidence(confidence)
                .entryPrice(entry)
                .entryZoneLow(entry  - 0.1 * atr)
                .entryZoneHigh(entry + 0.1 * atr)
                .stopLoss(sl).target1(t1).target2(t2)
                .timeframe(timeframe).regime(regime)
                .metadata(meta).build();
        sig.computeRiskReward();
        return sig;
    }
}
