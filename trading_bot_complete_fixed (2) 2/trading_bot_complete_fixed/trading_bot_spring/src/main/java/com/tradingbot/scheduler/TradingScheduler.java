package com.tradingbot.scheduler;

import com.tradingbot.model.dto.OHLCVBar;
import com.tradingbot.model.dto.RegimeResult;
import com.tradingbot.model.dto.RiskAssessment;
import com.tradingbot.model.dto.TradeSignal;
import com.tradingbot.model.entity.Signal;
import com.tradingbot.repository.SignalRepository;
import com.tradingbot.service.*;
import com.tradingbot.websocket.TradingWebSocketHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class TradingScheduler {

    private final MarketDataService      marketData;
    private final RegimeDetectionService regime;
    private final StrategyEngineService  strategies;
    private final RiskEngineService      risk;
    private final ExecutionEngineService execution;
    private final SignalRepository       signalRepo;
    private final TradingWebSocketHandler ws;
    private final LearningLoopService    learningLoop;
    private final NewsService            newsService;

    private volatile boolean running = true;

    @EventListener(ApplicationReadyEvent.class)
    public void onStart() {
        log.info("=== AI Trading Bot started ===");
    }

    // ─── Main trading loop — every 30 seconds ─────────────────────────────────

    @Scheduled(fixedDelay = 30_000)
    public void tradingLoop() {
        if (!running || !marketData.isMarketOpen()) return;

        try {
            // ── Gate 0: Skip high-impact news windows ────────────────────────
            if (newsService.isHighImpactWindow()) {
                log.info("TradingLoop: skipping — high-impact news window [{}]",
                        newsService.getCurrentNewsRisk());
                return;
            }

            double vix = marketData.getGlobalContext().getIndiaVix();
            var nifty  = marketData.getSnapshot("NIFTY").orElse(null);
            if (nifty == null) return;

            OHLCVBar[] bars = marketData.getHistoricalBars("NIFTY", "3mo", "15m");
            if (bars.length < 50) return;

            // 1. Detect regime — NEWS_DRIVEN override if news service flags it
            RegimeResult regimeResult = regime.detect(bars, vix, nifty.getPcr());
            if (newsService.isNewsDrivenMarket()) {
                log.info("TradingLoop: market flagged as NEWS_DRIVEN — skipping signal generation");
                return;
            }

            // 2. Get best signal
            Optional<TradeSignal> sigOpt = strategies.getBestSignal(
                    "NIFTY", bars, regimeResult.getRegime(), vix);
            if (sigOpt.isEmpty()) return;
            TradeSignal sig = sigOpt.get();

            // 3. Persist signal entity (keep reference to mark actedOn later)
            Signal savedSignal = signalRepo.save(Signal.builder()
                    .id(UUID.randomUUID().toString()).symbol(sig.getSymbol())
                    .direction(sig.getDirection()).strategy(sig.getStrategyName())
                    .confidence(sig.getConfidence()).entryZoneLow(sig.getEntryZoneLow())
                    .entryZoneHigh(sig.getEntryZoneHigh()).stopLoss(sig.getStopLoss())
                    .target1(sig.getTarget1()).target2(sig.getTarget2())
                    .regime(sig.getRegime()).timeframe(sig.getTimeframe()).build());

            // 4. Risk evaluation — apply news-based position size multiplier
            double newsMultiplier = newsService.getPositionSizeMultiplier();
            RiskAssessment assessment = risk.evaluate(sig, nifty.getLtp(), 50, vix);
            if (!assessment.isApproved()) {
                log.info("Signal rejected: {}", assessment.getRejectionReason());
                return;
            }
            // Scale down position size on elevated news risk
            if (newsMultiplier < 1.0) {
                int scaledQty = Math.max(1, (int)(assessment.getAdjustedQuantity() * newsMultiplier));
                assessment = com.tradingbot.model.dto.RiskAssessment.builder()
                        .approved(true)
                        .adjustedQuantity(scaledQty)
                        .positionSizePct(assessment.getPositionSizePct() * newsMultiplier)
                        .maxLossOnTrade(assessment.getMaxLossOnTrade() * newsMultiplier)
                        .riskReward(assessment.getRiskReward())
                        .portfolioHeatAfter(assessment.getPortfolioHeatAfter() * newsMultiplier)
                        .build();
            }

            // 5. Execute
            Optional<String> tradeId = execution.execute(sig, assessment);
            tradeId.ifPresent(id -> {
                strategies.registerTrade();

                // ✅ FIX: Mark signal as acted on, link trade ID
                savedSignal.setActedOn(true);
                savedSignal.setTradeId(id);
                signalRepo.save(savedSignal);

                ws.broadcastNewTrade(id, sig.getSymbol(), sig.getDirection().name(),
                        sig.getEntryPrice(), sig.getStopLoss(), sig.getTarget1(),
                        sig.getConfidence());
                log.info("Trade executed: {} [news_mult={}%]", id,
                        String.format("%.0f", newsMultiplier * 100));
            });

        } catch (Exception e) {
            log.error("Trading loop error: {}", e.getMessage(), e);
        }
    }

    // ─── WebSocket market broadcast — every 5 seconds ─────────────────────────

    @Scheduled(fixedDelay = 5_000)
    public void broadcastMarket() {
        var nifty  = marketData.getSnapshot("NIFTY").orElse(null);
        var sensex = marketData.getSnapshot("SENSEX").orElse(null);
        if (nifty == null && sensex == null) return;
        ws.broadcastMarketUpdate(nifty, sensex, risk.summary());
    }

    // ─── EOD close all at 15:20 IST ───────────────────────────────────────────

    @Scheduled(cron = "0 20 15 * * MON-FRI", zone = "Asia/Kolkata")
    public void eodClose() {
        log.info("EOD: closing all open positions");
        execution.closeAll("eod");

        // ✅ FIX: Record daily performance for Learning Loop
        try {
            learningLoop.recordDailyPerformance();
        } catch (Exception e) {
            log.error("EOD learning loop error: {}", e.getMessage());
        }

        risk.resetDaily();
        log.info("EOD: daily performance recorded and PnL reset");
    }

    // ─── Weekly reset Monday 08:00 IST ────────────────────────────────────────

    @Scheduled(cron = "0 0 8 * * MON", zone = "Asia/Kolkata")
    public void weeklyReset() {
        risk.resetWeekly();
        try {
            learningLoop.generateWeeklyReport();
        } catch (Exception e) {
            log.error("Weekly report error: {}", e.getMessage());
        }
        log.info("Weekly PnL reset + learning report generated");
    }

    // ─── Monthly reset 1st of month ────────────────────────────────────────────

    @Scheduled(cron = "0 0 8 1 * *", zone = "Asia/Kolkata")
    public void monthlyReset() {
        risk.resetMonthly();
        log.info("Monthly PnL reset");
    }

    public void pause()  { running = false; log.info("Bot PAUSED"); }
    public void resume() { running = true;  log.info("Bot RESUMED"); }
    public boolean isRunning() { return running; }
}
