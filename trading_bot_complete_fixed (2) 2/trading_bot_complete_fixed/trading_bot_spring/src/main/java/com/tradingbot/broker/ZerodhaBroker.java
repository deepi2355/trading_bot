package com.tradingbot.broker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradingbot.config.TradingProperties;
import com.tradingbot.model.enums.TradeDirection;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Zerodha KiteConnect REST integration.
 * Set ACTIVE_BROKER=zerodha and provide API credentials in application.yml.
 * Full OAuth TOTP login must be completed externally; call setAccessToken() after login.
 */
@Component
@ConditionalOnProperty(name = "trading.active-broker", havingValue = "zerodha")
@Slf4j
@RequiredArgsConstructor
public class ZerodhaBroker implements BrokerClient {

    private static final String BASE = "https://api.kite.trade";

    private final TradingProperties props;
    private final OkHttpClient      http;
    private final ObjectMapper      mapper;

    private String accessToken;
    private final Map<String, Double> fillPrices = new ConcurrentHashMap<>();

    @Override public String getName() { return "zerodha"; }

    @Override
    public boolean login() {
        log.info("Zerodha: complete OAuth flow and call setAccessToken()");
        return accessToken != null && !accessToken.isBlank();
    }

    public void setAccessToken(String token) {
        this.accessToken = token;
        log.info("Zerodha access token set");
    }

    @Override
    public String placeMarketOrder(String symbol, TradeDirection direction, int quantity) {
        String txn  = direction == TradeDirection.LONG ? "BUY" : "SELL";
        RequestBody body = new FormBody.Builder()
                .add("variety",          "regular")
                .add("exchange",         "NFO")
                .add("tradingsymbol",    symbol)
                .add("transaction_type", txn)
                .add("quantity",         String.valueOf(quantity))
                .add("product",          "MIS")
                .add("order_type",       "MARKET")
                .add("tag",              "AI_BOT")
                .build();
        try {
            Request req = new Request.Builder()
                    .url(BASE + "/orders/regular")
                    .addHeader("X-Kite-Version", "3")
                    .addHeader("Authorization", "token " + props.getBroker().getZerodha().getApiKey() + ":" + accessToken)
                    .post(body).build();
            try (Response resp = http.newCall(req).execute()) {
                String json = resp.body() != null ? resp.body().string() : "{}";
                JsonNode node = mapper.readTree(json);
                if ("success".equals(node.path("status").asText())) {
                    String orderId = node.path("data").path("order_id").asText();
                    log.info("Zerodha order placed: {} {}", txn, orderId);
                    return orderId;
                }
                log.error("Zerodha order failed: {}", json);
                return null;
            }
        } catch (Exception e) {
            log.error("Zerodha placeOrder exception: {}", e.getMessage());
            return null;
        }
    }

    @Override
    public boolean cancelOrder(String orderId) {
        try {
            Request req = new Request.Builder()
                    .url(BASE + "/orders/regular/" + orderId)
                    .addHeader("X-Kite-Version", "3")
                    .addHeader("Authorization", "token " + props.getBroker().getZerodha().getApiKey() + ":" + accessToken)
                    .delete().build();
            try (Response resp = http.newCall(req).execute()) {
                return resp.isSuccessful();
            }
        } catch (Exception e) {
            log.error("Cancel order error: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public double getAvailableCapital() {
        try {
            Request req = new Request.Builder()
                    .url(BASE + "/user/margins")
                    .addHeader("X-Kite-Version", "3")
                    .addHeader("Authorization", "token " + props.getBroker().getZerodha().getApiKey() + ":" + accessToken)
                    .get().build();
            try (Response resp = http.newCall(req).execute()) {
                String json = resp.body() != null ? resp.body().string() : "{}";
                return mapper.readTree(json).path("data").path("equity")
                        .path("available").path("live_balance").asDouble(0);
            }
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    public Optional<Double> getLastFillPrice(String orderId) {
        return Optional.ofNullable(fillPrices.get(orderId));
    }

    @Override
    public Optional<Double> getLastTradePrice(String symbol) {
        try {
            Request req = new Request.Builder()
                    .url(BASE + "/quote/ltp?i=NFO:" + symbol)
                    .addHeader("X-Kite-Version", "3")
                    .addHeader("Authorization", "token " + props.getBroker().getZerodha().getApiKey() + ":" + accessToken)
                    .get().build();
            try (Response resp = http.newCall(req).execute()) {
                String json = resp.body() != null ? resp.body().string() : "{}";
                double ltp = mapper.readTree(json).path("data")
                        .path("NFO:" + symbol).path("last_price").asDouble(0);
                return ltp > 0 ? Optional.of(ltp) : Optional.empty();
            }
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
