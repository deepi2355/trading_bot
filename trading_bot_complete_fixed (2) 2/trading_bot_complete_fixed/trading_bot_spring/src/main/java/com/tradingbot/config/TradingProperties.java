package com.tradingbot.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "trading")
public class TradingProperties {

    private boolean paperMode = true;
    private String activeBroker = "paper";
    private int maxTradesPerDay = 5;
    private double initialCapital = 1_000_000.0;

    private Risk risk = new Risk();
    private Broker broker = new Broker();

    @Data
    public static class Risk {
        private double maxDailyLossPct     = 0.02;
        private double maxWeeklyLossPct    = 0.04;
        private double maxMonthlyLossPct   = 0.08;
        private double maxPositionSizePct  = 0.10;
        private double maxPortfolioHeat    = 0.20;
        private double kellyFraction       = 0.25;
        private double minConfidence       = 0.65;
        private double minRiskReward       = 2.0;
    }

    @Data
    public static class Broker {
        private ZerodhaCfg zerodha = new ZerodhaCfg();
        private UpstoxCfg  upstox  = new UpstoxCfg();
        private AngelCfg   angel   = new AngelCfg();

        @Data public static class ZerodhaCfg {
            private String apiKey = "";
            private String apiSecret = "";
            private String userId = "";
            private String totpKey = "";
        }
        @Data public static class UpstoxCfg {
            private String apiKey = "";
            private String apiSecret = "";
        }
        @Data public static class AngelCfg {
            private String apiKey = "";
            private String clientId = "";
        }
    }
}
