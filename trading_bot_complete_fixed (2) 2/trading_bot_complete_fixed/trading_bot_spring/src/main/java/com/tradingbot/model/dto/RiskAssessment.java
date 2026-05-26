package com.tradingbot.model.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class RiskAssessment {
    private boolean approved;
    private String  rejectionReason;
    private int     adjustedQuantity;
    private double  positionSizePct;
    private double  maxLossOnTrade;
    private double  riskReward;
    private double  portfolioHeatAfter;
}
