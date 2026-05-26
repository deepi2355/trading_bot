package com.tradingbot.broker;

import com.tradingbot.model.enums.TradeDirection;

import java.util.Optional;

public interface BrokerClient {
    boolean login();
    String  placeMarketOrder(String symbol, TradeDirection direction, int quantity);
    boolean cancelOrder(String orderId);
    double  getAvailableCapital();
    Optional<Double> getLastFillPrice(String orderId);
    Optional<Double> getLastTradePrice(String symbol);
    String  getName();
}
