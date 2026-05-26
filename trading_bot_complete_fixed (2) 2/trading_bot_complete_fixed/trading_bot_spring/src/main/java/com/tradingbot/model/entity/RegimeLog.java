package com.tradingbot.model.entity;

import com.tradingbot.model.enums.MarketRegime;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "regime_logs")
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class RegimeLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private MarketRegime regime;

    private Double confidence;
    private Double vix;
    private Double trendStrength;
    private Double adx;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
