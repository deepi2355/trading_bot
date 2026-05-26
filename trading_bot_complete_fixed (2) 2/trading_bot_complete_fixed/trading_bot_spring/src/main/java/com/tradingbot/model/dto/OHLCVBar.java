package com.tradingbot.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OHLCVBar {
    private LocalDateTime timestamp;
    private double open;
    private double high;
    private double low;
    private double close;
    private long   volume;
    private long   oi;

    public static double[] opens(OHLCVBar[] bars) {
        double[] arr = new double[bars.length];
        for (int i = 0; i < bars.length; i++) arr[i] = bars[i].open;
        return arr;
    }

    public static double[] closes(OHLCVBar[] bars) {
        double[] arr = new double[bars.length];
        for (int i = 0; i < bars.length; i++) arr[i] = bars[i].close;
        return arr;
    }

    public static double[] highs(OHLCVBar[] bars) {
        double[] arr = new double[bars.length];
        for (int i = 0; i < bars.length; i++) arr[i] = bars[i].high;
        return arr;
    }

    public static double[] lows(OHLCVBar[] bars) {
        double[] arr = new double[bars.length];
        for (int i = 0; i < bars.length; i++) arr[i] = bars[i].low;
        return arr;
    }

    public static long[] volumes(OHLCVBar[] bars) {
        long[] arr = new long[bars.length];
        for (int i = 0; i < bars.length; i++) arr[i] = bars[i].volume;
        return arr;
    }
}
