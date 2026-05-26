package com.tradingbot.service;

import com.tradingbot.indicator.TechnicalIndicators;
import com.tradingbot.model.dto.OHLCVBar;
import com.tradingbot.model.dto.RegimeResult;
import com.tradingbot.model.entity.RegimeLog;
import com.tradingbot.model.enums.MarketRegime;
import com.tradingbot.repository.RegimeLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class RegimeDetectionService {

    private final RegimeLogRepository regimeLogRepo;

    public RegimeResult detect(OHLCVBar[] bars, double vix, double pcr) {
        if (bars == null || bars.length < 30) {
            return RegimeResult.builder()
                    .regime(MarketRegime.UNKNOWN).confidence(0.5)
                    .vix(vix).build();
        }

        double[] close  = OHLCVBar.closes(bars);
        double[] high   = OHLCVBar.highs(bars);
        double[] low    = OHLCVBar.lows(bars);
        int      n      = bars.length;

        // ADX — trend strength
        double adx = TechnicalIndicators.latestAdx(high, low, close, 14);

        // EMAs
        double[] ema20  = TechnicalIndicators.ema(close, 20);
        double[] ema50  = TechnicalIndicators.ema(close, 50);
        double trendDir = Math.signum(ema20[n - 1] - ema50[n - 1]);

        // Historical volatility (20-day)
        double[] rsi    = TechnicalIndicators.rsi(close, 14);
        double currRsi  = TechnicalIndicators.last(rsi);

        // Volatility rank
        double histVol  = computeHistVol(close, 20);
        double volRank  = computeVolRank(close, histVol);

        // Volume analysis for LOW_LIQUIDITY detection
        long[] vols = OHLCVBar.volumes(bars);
        double avgVol20 = 0;
        for (int i = n - 21; i < n - 1; i++) avgVol20 += vols[i];
        avgVol20 /= 20;
        double currVolRatio = avgVol20 > 0 ? (double) vols[n - 1] / avgVol20 : 1.0;

        // TRAP detection: strong move followed by immediate reversal (stop hunt)
        double recentHigh = high[n - 1], recentLow = low[n - 1];
        for (int i = Math.max(0, n - 6); i < n; i++) {
            if (high[i] > recentHigh) recentHigh = high[i];
            if (low[i]  < recentLow)  recentLow  = low[i];
        }
        double range      = recentHigh - recentLow;
        boolean bullishTrap = close[n - 1] < close[n - 3] - range * 0.4 && close[n - 3] > close[n - 5];
        boolean bearishTrap = close[n - 1] > close[n - 3] + range * 0.4 && close[n - 3] < close[n - 5];

        // Rule-based classification
        MarketRegime regime;
        double       confidence;

        if (currVolRatio < 0.30 && adx < 22) {
            // Very low volume — thinly traded, avoid
            regime     = MarketRegime.LOW_LIQUIDITY;
            confidence = 0.78;
        } else if ((bullishTrap || bearishTrap) && vix > 18 && adx < 30) {
            // Stop hunt / manipulation pattern detected
            regime     = MarketRegime.TRAP;
            confidence = 0.70;
        } else if (vix > 25 || volRank > 0.85) {
            regime = MarketRegime.VOLATILE;
            confidence = 0.80;
        } else if (adx > 30) {
            regime     = trendDir > 0 ? MarketRegime.TRENDING_BULLISH : MarketRegime.TRENDING_BEARISH;
            confidence = Math.min(0.95, 0.60 + adx / 100.0);
        } else if (adx < 20 && histVol < 15) {
            regime     = MarketRegime.RANGE_BOUND;
            confidence = 0.75;
        } else if (pcr < 0.6 || pcr > 1.4) {
            regime     = trendDir > 0 ? MarketRegime.TRENDING_BULLISH : MarketRegime.TRENDING_BEARISH;
            confidence = 0.65;
        } else {
            regime     = MarketRegime.RANGE_BOUND;
            confidence = 0.60;
        }

        RegimeResult result = RegimeResult.builder()
                .regime(regime).confidence(confidence)
                .trendStrength(adx).adx(adx)
                .volatilityRank(volRank).vix(vix).rsi(currRsi)
                .build();

        // Persist
        try {
            regimeLogRepo.save(RegimeLog.builder()
                    .regime(regime).confidence(confidence)
                    .vix(vix).trendStrength(adx).adx(adx).build());
        } catch (Exception e) {
            log.warn("Failed to persist regime log: {}", e.getMessage());
        }
        log.info("Regime: {} conf={} ADX={} VIX={}", regime,
                String.format("%.2f", confidence), String.format("%.1f", adx), String.format("%.2f", vix));
        return result;
    }

    private double computeHistVol(double[] close, int period) {
        if (close.length < period + 1) return 15.0;
        double[] returns = new double[period];
        for (int i = close.length - period; i < close.length; i++) {
            double ret = Math.log(close[i] / (close[i - 1] + 1e-10));
            returns[i - (close.length - period)] = ret;
        }
        double mean = 0;
        for (double r : returns) mean += r;
        mean /= returns.length;
        double var = 0;
        for (double r : returns) var += (r - mean) * (r - mean);
        return Math.sqrt(var / returns.length) * Math.sqrt(252) * 100;
    }

    private double computeVolRank(double[] close, double currentVol) {
        if (close.length < 40) return 0.5;
        int count = 0, total = 0;
        for (int i = 20; i < close.length; i++) {
            double hv = computeHistVol(java.util.Arrays.copyOfRange(close, i - 20, i), 20);
            if (hv <= currentVol) count++;
            total++;
        }
        return total > 0 ? (double) count / total : 0.5;
    }
}
