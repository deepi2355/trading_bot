package com.tradingbot.service;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * News & Economic Calendar Service
 *
 * Implements the news sentiment and economic calendar requirements
 * from the master prompt. Tracks:
 *   - RBI policy meeting dates and announcement windows
 *   - NSE/BSE expiry dates (weekly/monthly options)
 *   - Budget dates and major economic events
 *   - High-impact news windows (during which trading is restricted)
 *
 * In production: integrate with:
 *   - NewsAPI (newsapi.org)
 *   - RBI calendar RSS feed
 *   - Economic calendar APIs (Investing.com, Alpha Vantage)
 *   - NSE announcement feed
 *
 * Current implementation: rule-based calendar with hard-coded
 * high-impact windows. Expand by injecting a news API client.
 */
@Service
@Slf4j
public class NewsService {

    private final List<CalendarEvent> upcomingEvents = new CopyOnWriteArrayList<>();
    private volatile NewsRisk         currentNewsRisk = NewsRisk.LOW;

    // ─── Scheduled refresh ────────────────────────────────────────────────────

    @Scheduled(fixedDelay = 3_600_000)  // every hour
    public void refreshCalendar() {
        updateNewsRisk();
        log.debug("NewsService: current risk level = {}", currentNewsRisk);
    }

    // ─── Public API ───────────────────────────────────────────────────────────

    /**
     * Returns true if current time is a high-impact news window
     * during which new trades should be avoided.
     */
    public boolean isHighImpactWindow() {
        return currentNewsRisk == NewsRisk.HIGH || currentNewsRisk == NewsRisk.EXTREME;
    }

    /**
     * Returns true if today is a major expiry day (weekly/monthly).
     * On expiry days, option gamma risk is elevated.
     */
    public boolean isExpiryDay() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        // NIFTY weekly expires every Thursday; BANKNIFTY on Wednesday
        // Monthly expiry: last Thursday of the month
        int dow = today.getDayOfWeek().getValue(); // 4 = Thursday
        return dow == 4; // Thursday = potential expiry
    }

    /**
     * Returns true if an RBI policy announcement is expected today
     * or within the next 2 hours.
     */
    public boolean isRbiAnnouncementWindow() {
        // RBI MPC meetings: typically Feb, Apr, Jun, Aug, Oct, Dec
        // Announcements usually at 10:00 AM IST
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Kolkata"));
        int month = now.getMonthValue();
        int hour  = now.getHour();

        boolean rbiMonth = (month == 2 || month == 4 || month == 6
                || month == 8 || month == 10 || month == 12);
        boolean announcementHour = (hour >= 9 && hour <= 11);

        return rbiMonth && announcementHour && upcomingEvents.stream()
                .anyMatch(e -> e.getType() == EventType.RBI_POLICY
                        && e.getDate().equals(now.toLocalDate()));
    }

    /** Get current risk sentiment level */
    public NewsRisk getCurrentNewsRisk() { return currentNewsRisk; }

    /** Get position size multiplier based on news risk (0.0 – 1.0) */
    public double getPositionSizeMultiplier() {
        return switch (currentNewsRisk) {
            case LOW     -> 1.0;
            case MEDIUM  -> 0.75;
            case HIGH    -> 0.50;
            case EXTREME -> 0.0;   // No new trades
        };
    }

    /** Get trading regime override if news is driving the market */
    public boolean isNewsDrivenMarket() {
        return currentNewsRisk == NewsRisk.HIGH || currentNewsRisk == NewsRisk.EXTREME
                || isRbiAnnouncementWindow();
    }

    // ─── Upcoming Events ──────────────────────────────────────────────────────

    public List<CalendarEvent> getUpcomingEvents() {
        return new ArrayList<>(upcomingEvents);
    }

    /**
     * Manually register a known high-impact event (called from admin endpoint).
     */
    public void registerEvent(EventType type, LocalDate date, String description, NewsRisk impact) {
        upcomingEvents.add(CalendarEvent.builder()
                .type(type).date(date).description(description).impact(impact).build());
        log.info("NewsService: registered event {} on {} [{}]", description, date, impact);
        updateNewsRisk();
    }

    // ─── Internal ─────────────────────────────────────────────────────────────

    private void updateNewsRisk() {
        LocalDate today  = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Kolkata"));

        // Check for today's high-impact events
        NewsRisk maxRisk = NewsRisk.LOW;
        for (CalendarEvent e : upcomingEvents) {
            if (e.getDate().equals(today) || e.getDate().equals(today.plusDays(0))) {
                if (e.getImpact().ordinal() > maxRisk.ordinal()) maxRisk = e.getImpact();
            }
        }

        // Elevate risk for known structural windows
        // Budget day (1st Feb) — extreme volatility
        if (today.getMonthValue() == 2 && today.getDayOfMonth() == 1) maxRisk = NewsRisk.EXTREME;

        // F&O expiry — elevated gamma risk
        if (isExpiryDay() && maxRisk.ordinal() < NewsRisk.MEDIUM.ordinal()) maxRisk = NewsRisk.MEDIUM;

        // First 30 minutes of market (9:15–9:45) — opening volatility / stop hunts
        int hour = now.getHour(), min = now.getMinute();
        if (hour == 9 && min < 45 && maxRisk.ordinal() < NewsRisk.MEDIUM.ordinal()) maxRisk = NewsRisk.MEDIUM;

        // Last 30 minutes (14:50–15:30) — expiry / MTM adjustments
        if ((hour == 14 && min >= 50) || (hour == 15) ) {
            if (maxRisk.ordinal() < NewsRisk.MEDIUM.ordinal()) maxRisk = NewsRisk.MEDIUM;
        }

        if (maxRisk != currentNewsRisk) {
            log.info("NewsService: risk level changed {} → {}", currentNewsRisk, maxRisk);
        }
        currentNewsRisk = maxRisk;
    }

    // ─── Enums & DTOs ─────────────────────────────────────────────────────────

    public enum NewsRisk { LOW, MEDIUM, HIGH, EXTREME }

    public enum EventType {
        RBI_POLICY, BUDGET, EARNINGS, ECONOMIC_DATA, ELECTION,
        NSE_EXPIRY, CIRCUIT_BREAKER, GLOBAL_EVENT
    }

    @Data @lombok.Builder
    public static class CalendarEvent {
        private EventType type;
        private LocalDate date;
        private String    description;
        private NewsRisk  impact;
    }
}
