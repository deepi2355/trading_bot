package com.tradingbot.service;

import com.tradingbot.config.TradingProperties;
import com.tradingbot.model.dto.RiskAssessment;
import com.tradingbot.model.dto.TradeSignal;
import com.tradingbot.model.enums.TradeDirection;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@Service
@Slf4j
@RequiredArgsConstructor
public class RiskEngineService {

    private final TradingProperties props;

    @Getter private double capital;
    @Getter private double dailyPnl     = 0.0;
    @Getter private double weeklyPnl    = 0.0;
    @Getter private double monthlyPnl   = 0.0;
    @Getter private double openPosValue = 0.0;
    @Getter private double peakCapital;
    @Getter private double drawdownPct  = 0.0;
    @Getter private int    tradesToday  = 0;
    @Getter private int    consecLosses = 0;

    private final AtomicBoolean circuitBreaker = new AtomicBoolean(false);
    private final AtomicReference<String> cbReason = new AtomicReference<>("");
    private LocalDate tradeDate = LocalDate.now();

    // lazy init from properties
    private boolean initialized = false;

    private void init() {
        if (!initialized) {
            capital = peakCapital = props.getInitialCapital();
            initialized = true;
        }
    }

    // ─── Evaluate ─────────────────────────────────────────────────────────────

    public RiskAssessment evaluate(TradeSignal signal, double currentPrice,
                                   int lotSize, double vix) {
        init();
        refreshDaily();

        if (circuitBreaker.get())
            return reject("Circuit breaker active: " + cbReason.get());

        TradingProperties.Risk r = props.getRisk();

        if (dailyPnl / capital < -r.getMaxDailyLossPct()) {
            triggerCb("Daily loss limit breached");
            return reject("Daily loss limit breached");
        }
        if (weeklyPnl / capital < -r.getMaxWeeklyLossPct())
            return reject("Weekly loss limit breached");
        if (monthlyPnl / capital < -r.getMaxMonthlyLossPct())
            return reject("Monthly loss limit breached");
        if (consecLosses >= 3 && signal.getConfidence() < r.getMinConfidence() + 0.05)
            return reject("Confidence too low after 3 consecutive losses");
        if (!signal.isValid(r.getMinConfidence(), r.getMinRiskReward()))
            return reject(String.format("Signal invalid: conf=%.2f RR=%.2f",
                    signal.getConfidence(), signal.getRiskReward()));

        int[] sizing = size(signal, currentPrice, lotSize, vix);
        int qty   = sizing[0];
        double maxLoss = Math.abs(currentPrice - signal.getStopLoss()) * qty;
        if (qty == 0) return reject("Position size = 0");

        double heat = (openPosValue + maxLoss) / capital;
        if (heat > r.getMaxPortfolioHeat())
            return reject("Portfolio heat would exceed " + (int)(r.getMaxPortfolioHeat()*100) + "%");

        double posPct = (qty * currentPrice) / capital;
        log.info("Trade APPROVED {} qty={} size={}% maxLoss={}",
                signal.getSymbol(), qty, String.format("%.1f", posPct * 100),
                String.format("%.0f", maxLoss));
        return RiskAssessment.builder()
                .approved(true).adjustedQuantity(qty).positionSizePct(posPct)
                .maxLossOnTrade(maxLoss).riskReward(signal.getRiskReward())
                .portfolioHeatAfter(heat).build();
    }

    // ─── Kelly + Volatility-adjusted sizing ───────────────────────────────────

    private int[] size(TradeSignal sig, double price, int lotSize, double vix) {
        double slDist = Math.abs(price - sig.getStopLoss());
        if (slDist == 0) return new int[]{0};

        TradingProperties.Risk r = props.getRisk();

        // FIX (Kelly bug): signal.confidence is signal QUALITY, NOT historical win rate.
        // Using confidence as win rate over-sizes positions by ~2.6x.
        // Use conservative empirical baseline (0.45) with small confidence tilt (capped 0.55).
        // Replace with rolling realized win rate per strategy once tracked.
        double empiricalWinRate = 0.45;
        double winRate = Math.min(0.55,
                empiricalWinRate + (sig.getConfidence() - 0.65) * 0.2);

        double rr      = sig.getRiskReward();
        double kelly   = (winRate * rr - (1 - winRate)) / rr;
        double frac    = Math.max(0, kelly) * r.getKellyFraction();
        if (frac <= 0) frac = 0.005;
        frac = Math.min(frac, r.getMaxPositionSizePct());

        if (vix > 22) frac *= 0.5;
        else if (vix > 18) frac *= 0.75;

        double riskRupees = capital * frac;
        int lots = (int) Math.max(1, Math.round(riskRupees / slDist / lotSize));
        return new int[]{lots * lotSize};
    }

    // ─── State mutation ───────────────────────────────────────────────────────

    public void recordResult(double pnl) {
        init();
        dailyPnl   += pnl;
        weeklyPnl  += pnl;
        monthlyPnl += pnl;
        capital    += pnl;
        tradesToday++;
        if (pnl < 0) consecLosses++; else consecLosses = 0;
        peakCapital  = Math.max(peakCapital, capital);
        drawdownPct  = (peakCapital - capital) / peakCapital;
        log.info("Trade result PnL={} capital={} dd={}%",
                String.format("%.0f", pnl), String.format("%.0f", capital),
                String.format("%.2f", drawdownPct * 100));
    }

    public void updateOpenPositionsValue(double value) { openPosValue = value; }

    public void resetDaily() {
        dailyPnl = 0; tradesToday = 0;
        if (circuitBreaker.get() && cbReason.get().contains("Daily")) {
            circuitBreaker.set(false); cbReason.set("");
            log.info("Daily circuit breaker reset");
        }
    }

    public void resetWeekly()  { weeklyPnl  = 0; }
    public void resetMonthly() { monthlyPnl = 0; }

    public boolean isCircuitBreakerActive() { return circuitBreaker.get(); }
    public String  getCircuitBreakerReason() { return cbReason.get(); }

    public void resetCircuitBreaker() {
        circuitBreaker.set(false); cbReason.set("");
        log.info("Circuit breaker manually reset");
    }

    public java.util.Map<String, Object> summary() {
        init();
        java.util.Map<String, Object> m = new java.util.HashMap<>();
        m.put("capital",                capital);
        m.put("daily_pnl",              dailyPnl);
        m.put("weekly_pnl",             weeklyPnl);
        m.put("monthly_pnl",            monthlyPnl);
        m.put("drawdown_pct",           drawdownPct);
        m.put("trades_today",           tradesToday);
        m.put("consecutive_losses",     consecLosses);
        m.put("circuit_breaker",        circuitBreaker.get());
        m.put("circuit_breaker_reason", cbReason.get());
        m.put("portfolio_heat",         capital > 0 ? openPosValue / capital : 0.0);
        return m;
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    private RiskAssessment reject(String reason) {
        log.warn("Trade REJECTED: {}", reason);
        return RiskAssessment.builder().approved(false).rejectionReason(reason)
                .adjustedQuantity(0).portfolioHeatAfter(
                        capital > 0 ? openPosValue / capital : 0.0).build();
    }

    private void triggerCb(String reason) {
        circuitBreaker.set(true); cbReason.set(reason);
        log.error("CIRCUIT BREAKER TRIGGERED: {}", reason);
    }

    private void refreshDaily() {
        LocalDate today = LocalDate.now();
        if (!today.equals(tradeDate)) { resetDaily(); tradeDate = today; }
    }
}
