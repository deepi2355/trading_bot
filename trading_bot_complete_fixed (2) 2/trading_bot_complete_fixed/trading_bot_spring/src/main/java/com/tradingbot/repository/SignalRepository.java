package com.tradingbot.repository;

import com.tradingbot.model.entity.Signal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SignalRepository extends JpaRepository<Signal, String> {
    List<Signal> findTop20ByOrderByCreatedAtDesc();
    List<Signal> findByActedOnFalseOrderByCreatedAtDesc();
}
