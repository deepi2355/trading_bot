package com.tradingbot.model.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "daily_performance")
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class DailyPerformance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false, length = 10)
    private String date;

    @Builder.Default private Double pnl           = 0.0;
    @Builder.Default private Double pnlPct        = 0.0;
    @Builder.Default private Integer tradesTaken  = 0;
    @Builder.Default private Integer wins         = 0;
    @Builder.Default private Integer losses       = 0;
    private Double maxDrawdown;
    private Double sharpe;
    private Double winRate;
    private Double profitFactor;
    private Double portfolioValue;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
