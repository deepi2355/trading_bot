package com.tradingbot.repository;

import com.tradingbot.model.entity.DailyPerformance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DailyPerformanceRepository extends JpaRepository<DailyPerformance, Long> {
    Optional<DailyPerformance> findByDate(String date);
    List<DailyPerformance> findTop30ByOrderByDateDesc();
    List<DailyPerformance> findAllByOrderByDateAsc();
}
