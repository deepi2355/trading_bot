package com.tradingbot.repository;

import com.tradingbot.model.entity.RegimeLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RegimeLogRepository extends JpaRepository<RegimeLog, Long> {
    Optional<RegimeLog> findTopByOrderByCreatedAtDesc();
}
