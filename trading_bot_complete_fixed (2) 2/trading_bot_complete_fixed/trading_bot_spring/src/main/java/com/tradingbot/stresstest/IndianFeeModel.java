package com.tradingbot.stresstest;

/**
 * Realistic NSE NIFTY Futures fee model (FY26 rates).
 * Source: NSE/SEBI/Zerodha rate cards. All values per round-trip unless noted.
 *
 * NIFTY Futures (NFO) — buy + sell of 1 lot (75 units):
 *   Brokerage: flat ₹20 per executed order × 2 = ₹40 (Zerodha/Dhan style)
 *   STT: 0.0125% on SELL side notional only
 *   Exchange (NSE FO): 0.00173% × total turnover (both sides)
 *   SEBI:  ₹10 per crore × total turnover = 0.0001%
 *   Stamp: 0.002% on BUY side only
 *   GST:   18% on (brokerage + exchange + SEBI)
 *
 * Options model also included for the ₹10K capital case (cannot afford futures).
 */
public final class IndianFeeModel {

    public enum Segment { FUTURES, OPTIONS }

    public static class FeeBreakdown {
        public double brokerage;
        public double stt;
        public double exchangeCharges;
        public double sebiCharges;
        public double stampDuty;
        public double gst;
        public double total;
    }

    /** Round-trip charges for a single position. price is per unit. */
    public static FeeBreakdown computeRoundTrip(double entryPrice, double exitPrice,
                                                int quantity, Segment segment) {
        FeeBreakdown f = new FeeBreakdown();
        double buyTurnover  = entryPrice * quantity;
        double sellTurnover = exitPrice * quantity;
        double turnover     = buyTurnover + sellTurnover;

        // Brokerage: flat ₹20/order, max ₹20
        f.brokerage = 20.0 * 2;

        if (segment == Segment.FUTURES) {
            // STT 0.0125% on sell side
            f.stt = 0.000125 * sellTurnover;
            // Exchange 0.00173%
            f.exchangeCharges = 0.0000173 * turnover;
            // Stamp 0.002% buy side
            f.stampDuty = 0.00002 * buyTurnover;
        } else {
            // OPTIONS: STT 0.0625% on sell side PREMIUM (intraday)
            f.stt = 0.000625 * sellTurnover;
            // Exchange 0.03503% on premium
            f.exchangeCharges = 0.0003503 * turnover;
            // Stamp 0.003% buy side
            f.stampDuty = 0.00003 * buyTurnover;
        }

        // SEBI ₹10 per crore = 0.0001%
        f.sebiCharges = 0.000001 * turnover;
        // GST 18% on (brokerage + exchange + SEBI)
        f.gst = 0.18 * (f.brokerage + f.exchangeCharges + f.sebiCharges);

        f.total = f.brokerage + f.stt + f.exchangeCharges
                + f.sebiCharges + f.stampDuty + f.gst;
        return f;
    }

    /** Realistic intraday slippage in price units (not %). */
    public static double slippagePerUnit(double price, double atr, double vix,
                                         boolean lowLiquidity) {
        // Base slippage = 0.5 ticks (NIFTY tick = 0.05)
        double base = 1.0;
        if (vix > 22) base *= 2.0;
        if (vix > 30) base *= 2.5;
        if (lowLiquidity) base *= 2.5;
        if (atr > 80) base *= 1.5;
        return base; // points per unit
    }

    /** Margin requirement for NIFTY futures (~14% notional). */
    public static double futuresMarginRequired(double price, int lotSize) {
        return price * lotSize * 0.14;
    }

    public static int niftyLotSize() { return 75; }
}
