package com.tradingbot.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradingbot.model.dto.GlobalContext;
import com.tradingbot.model.dto.MarketSnapshot;
import com.tradingbot.model.dto.OHLCVBar;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
@RequiredArgsConstructor
public class MarketDataService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final OkHttpClient  httpClient;
    private final ObjectMapper  mapper;

    private final Map<String, MarketSnapshot> snapshots    = new ConcurrentHashMap<>();
    private final Map<String, OHLCVBar[]>    ohlcvCache   = new ConcurrentHashMap<>();
    private volatile GlobalContext globalContext = GlobalContext.builder()
            .indiaVix(15.0).usdInr(84.0).crudeOil(75.0).gold(2000.0)
            .dowFutures(39000.0).nasdaqFutures(18000.0).timestamp(LocalDateTime.now()).build();

    // ─── Scheduled polls ──────────────────────────────────────────────────────

    @Scheduled(fixedDelay = 5_000)
    public void pollMarketData() {
        fetchYahooSnapshot("NIFTY",  "^NSEI");
        fetchYahooSnapshot("SENSEX", "^BSESN");
    }

    @Scheduled(fixedDelay = 60_000)
    public void pollGlobalContext() {
        fetchGlobalSymbol("india_vix",      "^INDIAVIX");
        fetchGlobalSymbol("usd_inr",        "USDINR=X");
        fetchGlobalSymbol("crude",          "CL=F");
        fetchGlobalSymbol("gold",           "GC=F");
        fetchGlobalSymbol("dow_futures",    "YM=F");
        fetchGlobalSymbol("nasdaq_futures", "NQ=F");
    }

    @Scheduled(fixedDelay = 30_000)
    public void pollOptionChain() {
        fetchNseOptionChain();
    }

    // ─── Yahoo Finance integration ────────────────────────────────────────────

    private void fetchYahooSnapshot(String name, String ticker) {
        String url = "https://query1.finance.yahoo.com/v8/finance/chart/" + ticker
                + "?interval=1m&range=1d";
        try {
            String body = get(url);
            if (body == null) return;
            JsonNode root  = mapper.readTree(body);
            JsonNode chart = root.path("chart").path("result").get(0);
            JsonNode meta  = chart.path("meta");
            JsonNode quote = chart.path("indicators").path("quote").get(0);

            double ltp   = meta.path("regularMarketPrice").asDouble(0);
            double open  = meta.path("chartPreviousClose").asDouble(ltp);
            long   vol   = quote.path("volume").isArray()
                    ? quote.path("volume").get(quote.path("volume").size() - 1).asLong(0) : 0L;

            MarketSnapshot snap = MarketSnapshot.builder()
                    .symbol(name).ltp(ltp).open(open)
                    .high(meta.path("regularMarketDayHigh").asDouble(ltp))
                    .low(meta.path("regularMarketDayLow").asDouble(ltp))
                    .close(ltp).volume(vol).timestamp(LocalDateTime.now(IST)).build();
            snapshots.put(name, snap);
        } catch (Exception e) {
            log.warn("Yahoo snapshot {} error: {}", name, e.getMessage());
        }
    }

    private void fetchGlobalSymbol(String key, String ticker) {
        String url = "https://query1.finance.yahoo.com/v8/finance/chart/" + ticker
                + "?interval=5m&range=1d";
        try {
            String body = get(url);
            if (body == null) return;
            JsonNode root  = mapper.readTree(body);
            JsonNode meta  = root.path("chart").path("result").get(0).path("meta");
            double   price = meta.path("regularMarketPrice").asDouble(0);

            GlobalContext.GlobalContextBuilder b = globalContext.toBuilder().timestamp(LocalDateTime.now(IST));
            switch (key) {
                case "india_vix"      -> b.indiaVix(price);
                case "usd_inr"        -> b.usdInr(price);
                case "crude"          -> b.crudeOil(price);
                case "gold"           -> b.gold(price);
                case "dow_futures"    -> b.dowFutures(price);
                case "nasdaq_futures" -> b.nasdaqFutures(price);
            }
            globalContext = b.build();
        } catch (Exception e) {
            log.warn("Global symbol {} error: {}", key, e.getMessage());
        }
    }

    // ─── NSE Option Chain ─────────────────────────────────────────────────────

    private void fetchNseOptionChain() {
        String url = "https://www.nseindia.com/api/option-chain-indices?symbol=NIFTY";
        try {
            // NSE requires a session cookie — first hit the base URL
            get("https://www.nseindia.com");
            String body = get(url);
            if (body == null) return;
            JsonNode root    = mapper.readTree(body);
            JsonNode records = root.path("records").path("data");
            long totalCeOi   = 0, totalPeOi = 0;
            for (JsonNode r : records) {
                totalCeOi += r.path("CE").path("openInterest").asLong(0);
                totalPeOi += r.path("PE").path("openInterest").asLong(0);
            }
            double pcr = totalCeOi > 0 ? (double) totalPeOi / totalCeOi : 1.0;
            MarketSnapshot nifty = snapshots.get("NIFTY");
            if (nifty != null) {
                snapshots.put("NIFTY", MarketSnapshot.builder()
                        .symbol(nifty.getSymbol()).ltp(nifty.getLtp())
                        .open(nifty.getOpen()).high(nifty.getHigh()).low(nifty.getLow())
                        .close(nifty.getClose()).volume(nifty.getVolume())
                        .vix(nifty.getVix()).pcr(pcr).timestamp(nifty.getTimestamp())
                        .build());
            }
        } catch (Exception e) {
            log.warn("NSE option chain error: {}", e.getMessage());
        }
    }

    // ─── Historical OHLCV ─────────────────────────────────────────────────────

    public OHLCVBar[] getHistoricalBars(String symbol, String period, String interval) {
        String cacheKey = symbol + "_" + period + "_" + interval;
        OHLCVBar[] cached = ohlcvCache.get(cacheKey);
        if (cached != null && cached.length > 0) return cached;

        String ticker = symbol.equals("NIFTY") ? "^NSEI" : "^BSESN";
        String url = String.format(
                "https://query1.finance.yahoo.com/v8/finance/chart/%s?interval=%s&range=%s",
                ticker, interval, period);
        try {
            String body = get(url);
            if (body == null) return new OHLCVBar[0];
            JsonNode root = mapper.readTree(body);
            JsonNode chart = root.path("chart").path("result").get(0);
            JsonNode timestamps = chart.path("timestamp");
            JsonNode quote = chart.path("indicators").path("quote").get(0);

            List<OHLCVBar> bars = new ArrayList<>();
            for (int i = 0; i < timestamps.size(); i++) {
                double o = quote.path("open").get(i).asDouble(0);
                double h = quote.path("high").get(i).asDouble(0);
                double l = quote.path("low").get(i).asDouble(0);
                double c = quote.path("close").get(i).asDouble(0);
                long   v = quote.path("volume").get(i).asLong(0);
                if (c > 0) {
                    bars.add(OHLCVBar.builder().open(o).high(h).low(l).close(c).volume(v)
                            .timestamp(LocalDateTime.ofEpochSecond(
                                    timestamps.get(i).asLong(), 0, IST.getRules().getOffset(
                                            java.time.Instant.now()))).build());
                }
            }
            OHLCVBar[] result = bars.toArray(new OHLCVBar[0]);
            if (result.length > 0) ohlcvCache.put(cacheKey, result);
            return result;
        } catch (Exception e) {
            log.error("Historical data fetch error for {}: {}", symbol, e.getMessage());
            return new OHLCVBar[0];
        }
    }

    // ─── Public getters ───────────────────────────────────────────────────────

    public Optional<MarketSnapshot> getSnapshot(String symbol) {
        return Optional.ofNullable(snapshots.get(symbol));
    }

    public GlobalContext getGlobalContext() { return globalContext; }

    public boolean isMarketOpen() {
        ZonedDateTime now = ZonedDateTime.now(IST);
        int dow = now.getDayOfWeek().getValue();
        if (dow >= 6) return false;
        int h = now.getHour(), m = now.getMinute();
        int totalMins = h * 60 + m;
        return totalMins >= 9 * 60 + 15 && totalMins <= 15 * 60 + 30;
    }

    public String getVixRegime() {
        double vix = globalContext.getIndiaVix();
        if (vix < 12) return "LOW_VOLATILITY";
        if (vix < 16) return "NORMAL";
        if (vix < 22) return "ELEVATED";
        if (vix < 30) return "HIGH";
        return "EXTREME";
    }

    // ─── HTTP helper ──────────────────────────────────────────────────────────

    private String get(String url) throws Exception {
        Request req = new Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0")
                .header("Accept", "application/json")
                .build();
        try (Response resp = httpClient.newCall(req).execute()) {
            return resp.isSuccessful() && resp.body() != null ? resp.body().string() : null;
        }
    }
}
