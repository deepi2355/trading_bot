package com.tradingbot.model.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class MarketSnapshot {
    private String        symbol;
    private double        ltp;
    private double        open;
    private double        high;
    private double        low;
    private double        close;
    private long          volume;
    private long          oi;
    private double        vix;
    private double        pcr;
    private double        bid;
    private double        ask;
    private LocalDateTime timestamp;
}
