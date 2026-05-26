package com.tradingbot.indicator;

/**
 * Self-contained technical indicator library.
 * All methods operate on double[] arrays (index 0 = oldest bar).
 */
public final class TechnicalIndicators {

    private TechnicalIndicators() {}

    // ─── EMA ──────────────────────────────────────────────────────────────────

    public static double[] ema(double[] src, int period) {
        if (src.length < period) return new double[]{src[src.length - 1]};
        double k = 2.0 / (period + 1);
        double[] result = new double[src.length];
        result[0] = src[0];
        for (int i = 1; i < src.length; i++)
            result[i] = src[i] * k + result[i - 1] * (1 - k);
        return result;
    }

    // ─── SMA ──────────────────────────────────────────────────────────────────

    public static double[] sma(double[] src, int period) {
        if (src.length < period) return new double[]{avg(src, 0, src.length)};
        double[] result = new double[src.length - period + 1];
        for (int i = 0; i < result.length; i++)
            result[i] = avg(src, i, i + period);
        return result;
    }

    // ─── RSI ──────────────────────────────────────────────────────────────────

    public static double[] rsi(double[] close, int period) {
        if (close.length <= period) return new double[]{50.0};
        double[] gains = new double[close.length - 1];
        double[] losses = new double[close.length - 1];
        for (int i = 0; i < gains.length; i++) {
            double delta = close[i + 1] - close[i];
            gains[i]  = Math.max(delta, 0);
            losses[i] = Math.max(-delta, 0);
        }
        double[] result = new double[gains.length - period + 1];
        for (int i = 0; i < result.length; i++) {
            double avgGain = avg(gains, i, i + period);
            double avgLoss = avg(losses, i, i + period);
            double rs = avgLoss == 0 ? 100 : avgGain / avgLoss;
            result[i] = 100 - (100 / (1 + rs));
        }
        return result;
    }

    // ─── ATR ──────────────────────────────────────────────────────────────────

    public static double[] atr(double[] high, double[] low, double[] close, int period) {
        int n = high.length;
        if (n < 2) return new double[]{high[n - 1] - low[n - 1]};
        double[] tr = new double[n - 1];
        for (int i = 1; i < n; i++) {
            tr[i - 1] = Math.max(high[i] - low[i],
                        Math.max(Math.abs(high[i] - close[i - 1]),
                                 Math.abs(low[i]  - close[i - 1])));
        }
        return sma(tr, period);
    }

    public static double latestAtr(double[] high, double[] low, double[] close, int period) {
        double[] a = atr(high, low, close, period);
        return a[a.length - 1];
    }

    // ─── Bollinger Bands ──────────────────────────────────────────────────────

    public static double[][] bollingerBands(double[] close, int period, double stdDev) {
        double[] mid   = sma(close, period);
        double[] upper = new double[mid.length];
        double[] lower = new double[mid.length];
        for (int i = 0; i < mid.length; i++) {
            double std = stdDev(close, i, i + period);
            upper[i] = mid[i] + stdDev * std;
            lower[i] = mid[i] - stdDev * std;
        }
        return new double[][]{lower, mid, upper};
    }

    // ─── VWAP ─────────────────────────────────────────────────────────────────

    public static double[] vwap(double[] high, double[] low, double[] close, long[] volume) {
        double[] result = new double[close.length];
        double cumTPV = 0, cumVol = 0;
        for (int i = 0; i < close.length; i++) {
            double tp = (high[i] + low[i] + close[i]) / 3.0;
            cumTPV += tp * volume[i];
            cumVol += volume[i];
            result[i] = cumVol > 0 ? cumTPV / cumVol : tp;
        }
        return result;
    }

    // ─── ADX ──────────────────────────────────────────────────────────────────

    public static double latestAdx(double[] high, double[] low, double[] close, int period) {
        int n = high.length;
        if (n <= period * 2) return 20.0;
        double[] posDM = new double[n - 1];
        double[] negDM = new double[n - 1];
        double[] tr    = new double[n - 1];
        for (int i = 1; i < n; i++) {
            double upMove   = high[i]  - high[i - 1];
            double downMove = low[i - 1] - low[i];
            posDM[i - 1] = (upMove > downMove && upMove > 0) ? upMove : 0;
            negDM[i - 1] = (downMove > upMove && downMove > 0) ? downMove : 0;
            tr[i - 1]    = Math.max(high[i] - low[i],
                           Math.max(Math.abs(high[i] - close[i - 1]),
                                    Math.abs(low[i]  - close[i - 1])));
        }
        double[] smTR  = sma(tr, period);
        double[] smPos = sma(posDM, period);
        double[] smNeg = sma(negDM, period);
        int len = Math.min(smTR.length, Math.min(smPos.length, smNeg.length));
        double[] dx = new double[len];
        for (int i = 0; i < len; i++) {
            double diPos = smTR[i] > 0 ? 100 * smPos[i] / smTR[i] : 0;
            double diNeg = smTR[i] > 0 ? 100 * smNeg[i] / smTR[i] : 0;
            double dSum  = diPos + diNeg;
            dx[i] = dSum > 0 ? 100 * Math.abs(diPos - diNeg) / dSum : 0;
        }
        double[] adxArr = sma(dx, period);
        return adxArr[adxArr.length - 1];
    }

    // ─── MACD ─────────────────────────────────────────────────────────────────

    public static double[] macd(double[] close, int fast, int slow, int signal) {
        double[] emaFast = ema(close, fast);
        double[] emaSlow = ema(close, slow);
        int len = Math.min(emaFast.length, emaSlow.length);
        double[] macdLine = new double[len];
        for (int i = 0; i < len; i++)
            macdLine[i] = emaFast[emaFast.length - len + i] - emaSlow[emaSlow.length - len + i];
        double[] signalLine = ema(macdLine, signal);
        return new double[]{macdLine[macdLine.length - 1], signalLine[signalLine.length - 1]};
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    private static double avg(double[] arr, int from, int to) {
        double sum = 0;
        for (int i = from; i < to; i++) sum += arr[i];
        return sum / (to - from);
    }

    private static double stdDev(double[] arr, int from, int to) {
        double mean = avg(arr, from, to);
        double var  = 0;
        for (int i = from; i < to; i++) var += (arr[i] - mean) * (arr[i] - mean);
        return Math.sqrt(var / (to - from));
    }

    public static double last(double[] arr) {
        return arr[arr.length - 1];
    }

    public static double prev(double[] arr) {
        return arr.length >= 2 ? arr[arr.length - 2] : arr[0];
    }
}
