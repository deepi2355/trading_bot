package com.tradingbot.service;

import com.tradingbot.broker.BrokerClient;
import com.tradingbot.model.dto.RiskAssessment;
import com.tradingbot.model.dto.TradeSignal;
import com.tradingbot.model.entity.Trade;
import com.tradingbot.model.enums.TradeDirection;
import com.tradingbot.model.enums.TradeStatus;
import com.tradingbot.repository.TradeRepository;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

@Service
@Slf4j
@RequiredArgsConstructor
public class ExecutionEngineService {

    private final BrokerClient      broker;
    private final TradeRepository   tradeRepo;
    private final RiskEngineService riskEngine;

    private final Map<String, ActivePosition> activePositions = new ConcurrentHashMap<>();

    @Getter
    public static class ActivePosition {
        public final String      tradeId;
        public final TradeSignal signal;
        public final double      entryPrice;
        public final int         quantity;
        public double            stopLoss;
        public final double      target1;
        public final double      target2;
        public double            unrealisedPnl;
        public boolean           partialExitDone;

        public ActivePosition(String id, TradeSignal sig, double ep, int qty) {
            tradeId   = id; signal = sig; entryPrice = ep; quantity = qty;
            stopLoss  = sig.getStopLoss(); target1 = sig.getTarget1(); target2 = sig.getTarget2();
        }
        public void updatePnl(double ltp) {
            unrealisedPnl = signal.getDirection() == TradeDirection.LONG
                    ? (ltp - entryPrice) * quantity : (entryPrice - ltp) * quantity;
        }
        public boolean shouldStopLoss(double ltp) {
            return signal.getDirection() == TradeDirection.LONG ? ltp <= stopLoss : ltp >= stopLoss;
        }
        public boolean shouldTarget1(double ltp) {
            if (partialExitDone) return false;
            return signal.getDirection() == TradeDirection.LONG ? ltp >= target1 : ltp <= target1;
        }
        public boolean shouldTarget2(double ltp) {
            return signal.getDirection() == TradeDirection.LONG ? ltp >= target2 : ltp <= target2;
        }
    }

    // ─── Execute a signal ─────────────────────────────────────────────────────

    public Optional<String> execute(TradeSignal signal, RiskAssessment risk) {
        if (!risk.isApproved()) {
            log.warn("Execution aborted: {}", risk.getRejectionReason());
            return Optional.empty();
        }
        try {
            String orderId = broker.placeMarketOrder(
                    signal.getSymbol(), signal.getDirection(), risk.getAdjustedQuantity());
            if (orderId == null) { log.error("Broker returned null order ID"); return Optional.empty(); }

            double fillPrice = broker.getLastFillPrice(orderId).orElse(signal.getEntryPrice());
            String tradeId   = UUID.randomUUID().toString();

            Trade t = Trade.builder()
                    .id(tradeId).symbol(signal.getSymbol())
                    .direction(signal.getDirection()).status(TradeStatus.OPEN)
                    .quantity(risk.getAdjustedQuantity())
                    .entryPrice(fillPrice).stopLoss(signal.getStopLoss())
                    .target(signal.getTarget1()).strategy(signal.getStrategyName())
                    .regime(signal.getRegime()).confidenceScore(signal.getConfidence())
                    .riskReward(signal.getRiskReward()).brokerOrderId(orderId)
                    .entryTime(LocalDateTime.now()).build();
            tradeRepo.save(t);

            activePositions.put(tradeId,
                    new ActivePosition(tradeId, signal, fillPrice, risk.getAdjustedQuantity()));
            log.info("Trade opened: {} {} {} @ {}", tradeId, signal.getDirection(),
                    signal.getSymbol(), fillPrice);
            return Optional.of(tradeId);
        } catch (Exception e) {
            log.error("Execution error: {}", e.getMessage(), e);
            return Optional.empty();
        }
    }

    // ─── Close a trade ────────────────────────────────────────────────────────

    public boolean closeTrade(String tradeId, String reason, Consumer<Double> onClose) {
        ActivePosition pos = activePositions.get(tradeId);
        if (pos == null) return false;
        try {
            TradeDirection closeDir = pos.signal.getDirection() == TradeDirection.LONG
                    ? TradeDirection.SHORT : TradeDirection.LONG;
            broker.placeMarketOrder(pos.signal.getSymbol(), closeDir, pos.quantity);
            double exitPrice = broker.getLastTradePrice(pos.signal.getSymbol()).orElse(pos.entryPrice);
            double pnl = pos.signal.getDirection() == TradeDirection.LONG
                    ? (exitPrice - pos.entryPrice) * pos.quantity
                    : (pos.entryPrice - exitPrice) * pos.quantity;
            double pnlPct = pnl / (pos.entryPrice * pos.quantity + 1e-10) * 100;

            tradeRepo.findById(tradeId).ifPresent(t -> {
                t.setExitPrice(exitPrice); t.setExitTime(LocalDateTime.now());
                t.setPnl(pnl); t.setPnlPct(pnlPct); t.setStatus(TradeStatus.CLOSED);
                tradeRepo.save(t);
            });
            activePositions.remove(tradeId);
            riskEngine.recordResult(pnl);
            if (onClose != null) onClose.accept(pnl);
            log.info("Trade closed: {} reason={} pnl={}", tradeId, reason, String.format("%.0f", pnl));
            return true;
        } catch (Exception e) {
            log.error("Close trade error: {}", e.getMessage());
            return false;
        }
    }

    // ─── SL/TP monitoring ─────────────────────────────────────────────────────

    @Scheduled(fixedDelay = 5_000)
    public void monitorPositions() {
        for (Map.Entry<String, ActivePosition> entry : activePositions.entrySet()) {
            String id = entry.getKey();
            ActivePosition pos = entry.getValue();
            try {
                double ltp = broker.getLastTradePrice(pos.signal.getSymbol()).orElse(0.0);
                if (ltp <= 0) continue;
                pos.updatePnl(ltp);

                if (pos.shouldStopLoss(ltp)) {
                    closeTrade(id, "stop_loss", null);
                    continue;
                }
                if (pos.shouldTarget1(ltp)) {
                    pos.partialExitDone = true;
                    pos.stopLoss = pos.entryPrice; // move SL to breakeven
                    log.info("T1 hit for {} — SL moved to breakeven", id);
                }
                if (pos.shouldTarget2(ltp)) {
                    closeTrade(id, "target2", null);
                }
            } catch (Exception e) {
                log.error("Monitor error for {}: {}", id, e.getMessage());
            }
        }
        riskEngine.updateOpenPositionsValue(
                activePositions.values().stream()
                        .mapToDouble(p -> p.entryPrice * p.quantity).sum());
    }

    // ─── EOD close all ────────────────────────────────────────────────────────

    public void closeAll(String reason) {
        new ArrayList<>(activePositions.keySet())
                .forEach(id -> closeTrade(id, reason, null));
    }

    public List<ActivePosition> getOpenPositions() { return new ArrayList<>(activePositions.values()); }
    public double getTotalUnrealisedPnl() {
        return activePositions.values().stream().mapToDouble(p -> p.unrealisedPnl).sum();
    }
}
