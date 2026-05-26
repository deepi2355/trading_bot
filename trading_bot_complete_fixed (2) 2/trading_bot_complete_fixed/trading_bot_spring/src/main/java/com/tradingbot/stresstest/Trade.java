package com.tradingbot.stresstest;

import java.time.Duration;
import java.time.LocalDateTime;

public class Trade {
    public int tradeNumber;
    public LocalDateTime entryTime;
    public LocalDateTime exitTime;
    public String direction;           // LONG / SHORT
    public double entryPrice;
    public double exitPrice;
    public double stopLoss;
    public double target;
    public int positionSize;           // units (lots × lot size)
    public double riskReward;
    public String indicatorSignals;
    public double confidenceScore;
    public String exitReason;
    public String strategy;
    public String regime;

    public double grossPnl;
    public double netPnl;
    public double mae;                 // Max Adverse Excursion (₹)
    public double mfe;                 // Max Favorable Excursion (₹)
    public double slippageImpact;      // ₹ lost to slippage
    public double totalCosts;          // brokerage+STT+exchange+GST+stamp+SEBI

    // Cost breakdown for transparency
    public double brokerage;
    public double stt;
    public double exchangeCharges;
    public double gst;
    public double stampDuty;
    public double sebiCharges;

    public long holdingMinutes() {
        if (entryTime == null || exitTime == null) return 0;
        return Duration.between(entryTime, exitTime).toMinutes();
    }

    public String toCsvRow() {
        return String.format(
            "%d,%s,%s,%s,%.2f,%.2f,%.2f,%.2f,%d,%.2f,\"%s\",%.2f,%d,%.2f,%.2f,%.2f,%.2f,%.2f,%s,%s,%s",
            tradeNumber, entryTime, exitTime, direction,
            entryPrice, exitPrice, stopLoss, target,
            positionSize, riskReward, indicatorSignals, confidenceScore,
            holdingMinutes(), grossPnl, netPnl, mae, mfe, slippageImpact,
            exitReason, strategy, regime);
    }

    public static String csvHeader() {
        return "trade,entry_time,exit_time,direction,entry,exit,sl,target,qty,rr,signals,conf,minutes,gross_pnl,net_pnl,mae,mfe,slippage,exit_reason,strategy,regime";
    }
}
