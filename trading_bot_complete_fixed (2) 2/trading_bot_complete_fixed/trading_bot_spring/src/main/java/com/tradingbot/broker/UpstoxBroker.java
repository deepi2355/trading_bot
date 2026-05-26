package com.tradingbot.broker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradingbot.model.enums.TradeDirection;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Upstox API v2 Broker Integration
 *
 * Requires application.yml:
 *   trading.broker.upstox.api-key:    <your-api-key>
 *   trading.broker.upstox.api-secret: <your-api-secret>
 *   trading.active-broker: upstox
 *
 * Access token must be set after OAuth2 PKCE flow by calling setAccessToken().
 * Upstox docs: https://upstox.com/developer/api-documentation/
 */
@Component
@ConditionalOnProperty(name = "trading.active-broker", havingValue = "upstox")
@Slf4j
public class UpstoxBroker implements BrokerClient {

    private static final String BASE_URL       = "https://api.upstox.com/v2";
    private static final String PRODUCT_MIS    = "I";   // Intraday
    private static final String ORDER_TYPE     = "MARKET";
    private static final String VALIDITY       = "DAY";
    private static final String EXCHANGE_NFO   = "NSE_FO";

    private final OkHttpClient   http;
    private final ObjectMapper   mapper;
    private volatile String      accessToken   = "";
    private volatile double      capital       = 1_000_000.0;
    private final Map<String, Double> fillPrices = new ConcurrentHashMap<>();

    public UpstoxBroker(OkHttpClient http, ObjectMapper mapper) {
        this.http   = http;
        this.mapper = mapper;
    }

    public void setAccessToken(String token) {
        this.accessToken = token;
        log.info("Upstox access token updated");
        refreshCapital();
    }

    @Override public String getName() { return "upstox"; }

    @Override
    public boolean login() {
        // Upstox uses OAuth2 PKCE — token must be set externally after user authorises.
        return !accessToken.isEmpty();
    }

    @Override
    public String placeMarketOrder(String symbol, TradeDirection direction, int qty) {
        if (accessToken.isEmpty()) { log.error("Upstox: no access token"); return null; }
        try {
            // Convert symbol to Upstox instrument key, e.g. "NIFTY" → "NSE_FO|Nifty Fut"
            String instrumentKey = resolveInstrumentKey(symbol);
            String txnType = direction == TradeDirection.LONG ? "BUY" : "SELL";

            String json = mapper.writeValueAsString(Map.of(
                    "quantity",        qty,
                    "product",         PRODUCT_MIS,
                    "validity",        VALIDITY,
                    "price",           0,
                    "instrument_token", instrumentKey,
                    "order_type",      ORDER_TYPE,
                    "transaction_type", txnType,
                    "disclosed_quantity", 0,
                    "trigger_price",   0,
                    "is_amo",          false
            ));

            Request req = new Request.Builder()
                    .url(BASE_URL + "/order/place")
                    .post(RequestBody.create(json, MediaType.get("application/json")))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Accept", "application/json")
                    .build();

            try (Response resp = http.newCall(req).execute()) {
                String body = resp.body() != null ? resp.body().string() : "";
                if (!resp.isSuccessful()) {
                    log.error("Upstox placeOrder failed {}: {}", resp.code(), body);
                    return null;
                }
                JsonNode node  = mapper.readTree(body);
                String orderId = node.path("data").path("order_id").asText(null);
                log.info("Upstox order placed: {} {} {} qty={}", orderId, txnType, symbol, qty);
                // Store approximate fill price (actual fill fetched async)
                fillPrices.put(orderId, 0.0);
                return orderId;
            }
        } catch (Exception e) {
            log.error("Upstox placeOrder error: {}", e.getMessage(), e);
            return null;
        }
    }

    @Override
    public boolean cancelOrder(String orderId) {
        try {
            Request req = new Request.Builder()
                    .url(BASE_URL + "/order/cancel/" + orderId)
                    .delete()
                    .header("Authorization", "Bearer " + accessToken)
                    .build();
            try (Response resp = http.newCall(req).execute()) {
                return resp.isSuccessful();
            }
        } catch (Exception e) {
            log.error("Upstox cancelOrder error: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public double getAvailableCapital() { return capital; }

    @Override
    public Optional<Double> getLastFillPrice(String orderId) {
        // Fetch order details from Upstox to get actual fill price
        try {
            Request req = new Request.Builder()
                    .url(BASE_URL + "/order/details?order_id=" + orderId)
                    .get()
                    .header("Authorization", "Bearer " + accessToken)
                    .build();
            try (Response resp = http.newCall(req).execute()) {
                if (!resp.isSuccessful()) return Optional.empty();
                String body   = resp.body() != null ? resp.body().string() : "";
                JsonNode node = mapper.readTree(body);
                double avg    = node.path("data").path("average_price").asDouble(0);
                if (avg > 0) { fillPrices.put(orderId, avg); return Optional.of(avg); }
            }
        } catch (Exception e) {
            log.warn("Upstox getLastFillPrice error: {}", e.getMessage());
        }
        return Optional.ofNullable(fillPrices.get(orderId)).filter(p -> p > 0);
    }

    @Override
    public Optional<Double> getLastTradePrice(String symbol) {
        try {
            String key = resolveInstrumentKey(symbol);
            Request req = new Request.Builder()
                    .url(BASE_URL + "/market-quote/ltp?instrument_key=" + key)
                    .get()
                    .header("Authorization", "Bearer " + accessToken)
                    .build();
            try (Response resp = http.newCall(req).execute()) {
                if (!resp.isSuccessful()) return Optional.empty();
                String body   = resp.body() != null ? resp.body().string() : "";
                JsonNode data = mapper.readTree(body).path("data");
                double ltp    = data.fields().hasNext()
                        ? data.fields().next().getValue().path("last_price").asDouble(0)
                        : 0;
                return ltp > 0 ? Optional.of(ltp) : Optional.empty();
            }
        } catch (Exception e) {
            log.warn("Upstox getLastTradePrice error: {}", e.getMessage());
            return Optional.empty();
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────────

    private void refreshCapital() {
        try {
            Request req = new Request.Builder()
                    .url(BASE_URL + "/user/get-funds-and-margin?segment=SEC")
                    .get()
                    .header("Authorization", "Bearer " + accessToken)
                    .build();
            try (Response resp = http.newCall(req).execute()) {
                if (!resp.isSuccessful()) return;
                String body = resp.body() != null ? resp.body().string() : "";
                JsonNode equity = mapper.readTree(body).path("data").path("equity");
                double available = equity.path("available_margin").asDouble(0);
                if (available > 0) capital = available;
                log.info("Upstox capital refreshed: ₹{}", (long) capital);
            }
        } catch (Exception e) {
            log.warn("Upstox refreshCapital error: {}", e.getMessage());
        }
    }

    /**
     * Maps trading symbol to Upstox instrument key format.
     * In production, query /v2/instruments for current-month futures token.
     */
    private String resolveInstrumentKey(String symbol) {
        return switch (symbol.toUpperCase()) {
            case "NIFTY"  -> "NSE_FO|26000"; // placeholder — use live instrument search
            case "SENSEX" -> "BSE_FO|1";
            default       -> "NSE_FO|26000";
        };
    }
}
