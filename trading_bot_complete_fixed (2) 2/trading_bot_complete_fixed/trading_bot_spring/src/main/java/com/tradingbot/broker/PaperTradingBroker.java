package com.tradingbot.broker;

import com.tradingbot.config.TradingProperties;
import com.tradingbot.model.enums.TradeDirection;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

@Component
@ConditionalOnProperty(name = "trading.active-broker", havingValue = "paper", matchIfMissing = true)
@Slf4j
public class PaperTradingBroker implements BrokerClient {

    private static final double SLIPPAGE_PCT = 0.0005;

    private final AtomicReference<Double> capital;
    private final Map<String, Double>     lastFills  = new ConcurrentHashMap<>();
    private final Map<String, Double>     prices     = new ConcurrentHashMap<>();

    public PaperTradingBroker(TradingProperties props) {
        this.capital = new AtomicReference<>(props.getInitialCapital());
    }

    @Override public String  getName()  { return "paper"; }
    @Override public boolean login()    { log.info("[PAPER] Broker ready"); return true; }

    @Override
    public String placeMarketOrder(String symbol, TradeDirection direction, int quantity) {
        double price     = prices.getOrDefault(symbol, 22000.0);
        double slippage  = price * SLIPPAGE_PCT;
        double fillPrice = direction == TradeDirection.LONG ? price + slippage : price - slippage;
        double cost      = fillPrice * quantity;

        if (direction == TradeDirection.LONG) {
            capital.updateAndGet(c -> c - cost);
        } else {
            capital.updateAndGet(c -> c + cost);
        }
        String orderId = UUID.randomUUID().toString().substring(0, 8);
        lastFills.put(orderId, fillPrice);
        log.info("[PAPER] {} {} {} @ {} order={}", direction, quantity, symbol,
                String.format("%.2f", fillPrice), orderId);
        return orderId;
    }

    @Override public boolean cancelOrder(String orderId) { return true; }
    @Override public double  getAvailableCapital()       { return capital.get(); }

    @Override
    public Optional<Double> getLastFillPrice(String orderId) {
        return Optional.ofNullable(lastFills.get(orderId));
    }

    @Override
    public Optional<Double> getLastTradePrice(String symbol) {
        return Optional.ofNullable(prices.get(symbol));
    }

    /** Called by market data service to keep prices current. */
    public void updatePrice(String symbol, double price) {
        prices.put(symbol, price);
    }
}
