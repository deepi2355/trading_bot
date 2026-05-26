package com.tradingbot.model.dto;

import com.tradingbot.model.enums.MarketRegime;
import com.tradingbot.model.enums.TradeDirection;
import lombok.Builder;
import lombok.Data;

import java.util.HashMap;
import java.util.Map;

@Data
@Builder
public class TradeSignal {

    private String         symbol;
    private TradeDirection direction;
    private String         strategyName;
    private double         confidence;
    private double         entryPrice;
    private double         entryZoneLow;
    private double         entryZoneHigh;
    private double         stopLoss;
    private double         target1;
    private double         target2;
    private String         timeframe;
    private MarketRegime   regime;
    @Builder.Default
    private double         riskReward = 0.0;
    @Builder.Default
    private Map<String, Object> metadata = new HashMap<>();

    /** Compute RR after build. */
    public void computeRiskReward() {
        double slDist  = Math.abs(entryPrice - stopLoss);
        double t1Dist  = Math.abs(target1    - entryPrice);
        this.riskReward = slDist > 0 ? Math.round(t1Dist / slDist * 100.0) / 100.0 : 0.0;
    }

    public boolean isValid(double minConf, double minRR) {
        return confidence  >= minConf
            && riskReward  >= minRR
            && stopLoss    > 0
            && target1     > 0;
    }
}
