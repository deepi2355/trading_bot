package com.tradingbot.repository;

import com.tradingbot.model.entity.Trade;
import com.tradingbot.model.enums.TradeStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface TradeRepository extends JpaRepository<Trade, String> {

    List<Trade> findByStatusOrderByCreatedAtDesc(TradeStatus status);

    List<Trade> findTop50ByOrderByCreatedAtDesc();

    List<Trade> findByEntryTimeBetween(LocalDateTime from, LocalDateTime to);

    @Query("SELECT t FROM Trade t WHERE t.status = 'OPEN' ORDER BY t.entryTime DESC")
    List<Trade> findOpenTrades();

    @Query("SELECT COUNT(t) FROM Trade t WHERE t.status = 'CLOSED' AND t.entryTime >= :from")
    long countTradesSince(LocalDateTime from);

    @Query("SELECT COALESCE(SUM(t.pnl), 0) FROM Trade t WHERE t.entryTime >= :from")
    double sumPnlSince(LocalDateTime from);
}
