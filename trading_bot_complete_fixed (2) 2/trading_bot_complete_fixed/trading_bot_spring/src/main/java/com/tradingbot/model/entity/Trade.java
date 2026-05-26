package com.tradingbot.model.entity;

import com.tradingbot.model.enums.*;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "trades", indexes = {
        @Index(name = "idx_trades_symbol_status", columnList = "symbol,status"),
        @Index(name = "idx_trades_created_at",    columnList = "created_at")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Trade {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 50)
    private String symbol;

    @Enumerated(EnumType.STRING)
    private InstrumentType instrumentType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TradeDirection direction;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private TradeStatus status = TradeStatus.PENDING;

    private Integer quantity;
    private Double  entryPrice;
    private Double  exitPrice;
    private Double  stopLoss;
    private Double  target;
    private Double  strike;
    private String  expiry;

    @Builder.Default
    private Double pnl    = 0.0;
    @Builder.Default
    private Double pnlPct = 0.0;

    @Column(length = 100)
    private String strategy;

    @Enumerated(EnumType.STRING)
    private MarketRegime regime;

    private Double confidenceScore;
    private Double riskReward;

    @Column(length = 100)
    private String brokerOrderId;

    private LocalDateTime entryTime;
    private LocalDateTime exitTime;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
