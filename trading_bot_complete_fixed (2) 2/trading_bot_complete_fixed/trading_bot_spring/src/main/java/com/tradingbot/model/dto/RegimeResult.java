package com.tradingbot.model.dto;

import com.tradingbot.model.enums.MarketRegime;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class RegimeResult {
    private MarketRegime regime;
    private double       confidence;
    private double       trendStrength;
    private double       volatilityRank;
    private double       adx;
    private double       vix;
    private double       rsi;
}
