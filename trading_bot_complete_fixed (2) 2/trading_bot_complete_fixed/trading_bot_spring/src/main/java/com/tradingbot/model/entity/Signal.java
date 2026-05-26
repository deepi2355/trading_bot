package com.tradingbot.model.entity;

import com.tradingbot.model.enums.MarketRegime;
import com.tradingbot.model.enums.TradeDirection;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "signals", indexes = {
        @Index(name = "idx_signals_symbol_created", columnList = "symbol,created_at")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Signal {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 50)
    private String symbol;

    @Enumerated(EnumType.STRING)
    private TradeDirection direction;

    @Column(length = 100)
    private String strategy;

    private Double confidence;
    private Double entryZoneLow;
    private Double entryZoneHigh;
    private Double stopLoss;
    private Double target1;
    private Double target2;

    @Enumerated(EnumType.STRING)
    private MarketRegime regime;

    @Column(length = 10)
    private String timeframe;

    @Builder.Default
    private Boolean actedOn = false;

    @Column(length = 36)
    private String tradeId;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
