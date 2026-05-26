package com.tradingbot.stresstest;

import java.time.LocalDateTime;

public class Bar {
    public final LocalDateTime timestamp;
    public final double open, high, low, close;
    public final long volume;

    public Bar(LocalDateTime ts, double o, double h, double l, double c, long v) {
        this.timestamp = ts;
        this.open = o; this.high = h; this.low = l; this.close = c;
        this.volume = v;
    }
}
