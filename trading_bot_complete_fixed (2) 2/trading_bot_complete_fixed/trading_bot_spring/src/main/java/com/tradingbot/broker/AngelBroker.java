package com.tradingbot.broker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradingbot.model.enums.TradeDirection;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Angel One Smart API Broker Integration
 *
 * Requires application.yml:
 *   trading.broker.angel.api-key:    <your-api-key>
 *   trading.broker.angel.client-id:  <your-client-id>
 *   trading.active-broker: angel
 *
 * JWT token must be set after login by calling setJwtToken().
 * Angel Smart API docs: https://smartapi.angelone.in/docs
 */
@Component
@ConditionalOnProperty(name = "trading.active-broker", havingValue = "angel")
@Slf4j
public class AngelBroker implements BrokerClient {

    private static final String BASE_URL    = "https://apiconnect.angelbroking.com";
    private static final String PRODUCT_MIS = "INTRADAY";
    private static final String ORDER_TYPE  = "MARKET";
    private static final String EXCHANGE_NFO = "NFO";

    private final OkHttpClient   http;
    private final ObjectMapper   mapper;
    private final String         apiKey;
    private volatile String      jwtToken     = "";
    private volatile String      clientLocalIp = "127.0.0.1";
    private volatile String      macAddress    = "00:00:00:00:00:00";
    private volatile double      capital       = 1_000_000.0;
    private final Map<String, Double> fillPrices = new ConcurrentHashMap<>();

    public AngelBroker(OkHttpClient http, ObjectMapper mapper,
                       com.tradingbot.config.TradingProperties props) {
        this.http   = http;
        this.mapper = mapper;
        this.apiKey = props.getBroker().getAngel().getApiKey();
    }

    public void setJwtToken(String token) {
        this.jwtToken = token;
        log.info("Angel One JWT token updated");
        refreshCapital();
    }

    @Override public String getName() { return "angel"; }

    @Override
    public boolean login() {
        // Angel Smart API requires TOTP-based login; token managed externally.
        return !jwtToken.isEmpty();
    }

    @Override
    public String placeMarketOrder(String symbol, TradeDirection direction, int qty) {
        if (jwtToken.isEmpty()) { log.error("Angel: no JWT token"); return null; }
        try {
            String txnType    = direction == TradeDirection.LONG ? "BUY" : "SELL";
            String tradingSymbol = resolveSymbol(symbol);

            // Map.of() supports max 10 pairs; use LinkedHashMap for 12 fields
            Map<String, String> orderParams = new LinkedHashMap<>();
            orderParams.put("variety",         "NORMAL");
            orderParams.put("tradingsymbol",   tradingSymbol);
            orderParams.put("symboltoken",     resolveToken(symbol));
            orderParams.put("transactiontype", txnType);
            orderParams.put("exchange",        EXCHANGE_NFO);
            orderParams.put("ordertype",       ORDER_TYPE);
            orderParams.put("producttype",     PRODUCT_MIS);
            orderParams.put("duration",        "DAY");
            orderParams.put("price",           "0");
            orderParams.put("squareoff",       "0");
            orderParams.put("stoploss",        "0");
            orderParams.put("quantity",        String.valueOf(qty));
            String json = mapper.writeValueAsString(orderParams);

            Request req = new Request.Builder()
                    .url(BASE_URL + "/rest/secure/angelbroking/order/v1/placeOrder")
                    .post(RequestBody.create(json, MediaType.get("application/json")))
                    .header("Authorization",  "Bearer " + jwtToken)
                    .header("Content-Type",   "application/json")
                    .header("Accept",         "application/json")
                    .header("X-UserType",     "USER")
                    .header("X-SourceID",     "WEB")
                    .header("X-ClientLocalIP", clientLocalIp)
                    .header("X-MACAddress",   macAddress)
                    .header("X-PrivateKey",   apiKey)
                    .build();

            try (Response resp = http.newCall(req).execute()) {
                String body = resp.body() != null ? resp.body().string() : "";
                if (!resp.isSuccessful()) {
                    log.error("Angel placeOrder failed {}: {}", resp.code(), body);
                    return null;
                }
                JsonNode node    = mapper.readTree(body);
                String   orderId = node.path("data").path("orderid").asText(null);
                log.info("Angel order placed: {} {} {} qty={}", orderId, txnType, symbol, qty);
                fillPrices.put(orderId, 0.0);
                return orderId;
            }
        } catch (Exception e) {
            log.error("Angel placeOrder error: {}", e.getMessage(), e);
            return null;
        }
    }

    @Override
    public boolean cancelOrder(String orderId) {
        try {
            String json = mapper.writeValueAsString(
                    Map.of("variety", "NORMAL", "orderid", orderId));
            Request req = new Request.Builder()
                    .url(BASE_URL + "/rest/secure/angelbroking/order/v1/cancelOrder")
                    .post(RequestBody.create(json, MediaType.get("application/json")))
                    .header("Authorization", "Bearer " + jwtToken)
                    .header("X-PrivateKey",  apiKey)
                    .build();
            try (Response resp = http.newCall(req).execute()) {
                return resp.isSuccessful();
            }
        } catch (Exception e) {
            log.error("Angel cancelOrder error: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public double getAvailableCapital() { return capital; }

    @Override
    public Optional<Double> getLastFillPrice(String orderId) {
        try {
            Request req = new Request.Builder()
                    .url(BASE_URL + "/rest/secure/angelbroking/order/v1/details/" + orderId)
                    .get()
                    .header("Authorization", "Bearer " + jwtToken)
                    .header("X-PrivateKey",  apiKey)
                    .build();
            try (Response resp = http.newCall(req).execute()) {
                if (!resp.isSuccessful()) return Optional.empty();
                String body  = resp.body() != null ? resp.body().string() : "";
                JsonNode node = mapper.readTree(body);
                double avg    = node.path("data").path("averageprice").asDouble(0);
                if (avg > 0) { fillPrices.put(orderId, avg); return Optional.of(avg); }
            }
        } catch (Exception e) {
            log.warn("Angel getLastFillPrice error: {}", e.getMessage());
        }
        return Optional.ofNullable(fillPrices.get(orderId)).filter(p -> p > 0);
    }

    @Override
    public Optional<Double> getLastTradePrice(String symbol) {
        try {
            String json = mapper.writeValueAsString(Map.of(
                    "exchange", EXCHANGE_NFO,
                    "tradingsymbol", resolveSymbol(symbol),
                    "symboltoken", resolveToken(symbol)));
            Request req = new Request.Builder()
                    .url(BASE_URL + "/rest/secure/angelbroking/marketData/v1/getLTPData")
                    .post(RequestBody.create(json, MediaType.get("application/json")))
                    .header("Authorization", "Bearer " + jwtToken)
                    .header("X-PrivateKey",  apiKey)
                    .build();
            try (Response resp = http.newCall(req).execute()) {
                if (!resp.isSuccessful()) return Optional.empty();
                String body = resp.body() != null ? resp.body().string() : "";
                double ltp  = mapper.readTree(body).path("data").path("ltp").asDouble(0);
                return ltp > 0 ? Optional.of(ltp) : Optional.empty();
            }
        } catch (Exception e) {
            log.warn("Angel getLastTradePrice error: {}", e.getMessage());
            return Optional.empty();
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────────

    private void refreshCapital() {
        try {
            Request req = new Request.Builder()
                    .url(BASE_URL + "/rest/secure/angelbroking/user/v1/getRMS")
                    .get()
                    .header("Authorization", "Bearer " + jwtToken)
                    .header("X-PrivateKey",  apiKey)
                    .build();
            try (Response resp = http.newCall(req).execute()) {
                if (!resp.isSuccessful()) return;
                String body = resp.body() != null ? resp.body().string() : "";
                double net  = mapper.readTree(body).path("data").path("net").asDouble(0);
                if (net > 0) capital = net;
                log.info("Angel capital refreshed: ₹{}", (long) capital);
            }
        } catch (Exception e) {
            log.warn("Angel refreshCapital error: {}", e.getMessage());
        }
    }

    /**
     * Maps symbol to Angel One NFO trading symbol (current-month futures).
     * In production, fetch the live symbol list from /v1/searchscrip.
     */
    private String resolveSymbol(String symbol) {
        return switch (symbol.toUpperCase()) {
            case "NIFTY"  -> "NIFTY25JUNFUT";   // update monthly
            case "SENSEX" -> "SENSEX25JUNFUT";
            default       -> symbol + "25JUNFUT";
        };
    }

    private String resolveToken(String symbol) {
        return switch (symbol.toUpperCase()) {
            case "NIFTY"  -> "99926000"; // placeholder
            case "SENSEX" -> "99919000";
            default       -> "99926000";
        };
    }
}
