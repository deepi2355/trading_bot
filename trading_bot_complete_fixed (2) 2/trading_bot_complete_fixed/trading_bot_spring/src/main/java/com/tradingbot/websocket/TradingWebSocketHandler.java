package com.tradingbot.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

@Component
@Slf4j
@RequiredArgsConstructor
public class TradingWebSocketHandler extends TextWebSocketHandler {

    private final ObjectMapper mapper;
    private final Set<WebSocketSession> sessions = new CopyOnWriteArraySet<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
        log.info("WS connected: {} (total: {})", session.getId(), sessions.size());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
        log.info("WS disconnected: {} (total: {})", session.getId(), sessions.size());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        // ping/pong or client commands can be handled here
    }

    public void broadcast(Map<String, Object> payload) {
        try {
            String json = mapper.writeValueAsString(payload);
            TextMessage msg = new TextMessage(json);
            Set<WebSocketSession> dead = new CopyOnWriteArraySet<>();
            for (WebSocketSession s : sessions) {
                if (!s.isOpen()) { dead.add(s); continue; }
                try { s.sendMessage(msg); }
                catch (IOException e) { dead.add(s); }
            }
            sessions.removeAll(dead);
        } catch (Exception e) {
            log.error("WS broadcast error: {}", e.getMessage());
        }
    }

    public void broadcastMarketUpdate(Object nifty, Object sensex, Object risk) {
        broadcast(Map.of("type", "market_update", "nifty", nifty,
                "sensex", sensex, "risk", risk));
    }

    public void broadcastNewTrade(String tradeId, String symbol, String direction,
                                   double entry, double sl, double target, double conf) {
        broadcast(Map.of("type", "new_trade", "tradeId", tradeId, "symbol", symbol,
                "direction", direction, "entry", entry, "sl", sl, "target", target,
                "confidence", conf));
    }

    public void broadcastTradeClosed(String tradeId, double pnl, double pnlPct) {
        broadcast(Map.of("type", "trade_closed", "tradeId", tradeId,
                "pnl", pnl, "pnlPct", pnlPct));
    }
}
