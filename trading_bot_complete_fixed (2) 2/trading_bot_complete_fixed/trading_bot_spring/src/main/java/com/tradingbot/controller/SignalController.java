package com.tradingbot.controller;

import com.tradingbot.model.entity.Signal;
import com.tradingbot.repository.SignalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/signals")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class SignalController {

    private final SignalRepository signalRepo;

    @GetMapping
    public List<Signal> getSignals(@RequestParam(defaultValue = "20") int limit) {
        return signalRepo.findTop20ByOrderByCreatedAtDesc();
    }

    @GetMapping("/fresh")
    public List<Signal> getFreshSignals() {
        return signalRepo.findByActedOnFalseOrderByCreatedAtDesc();
    }
}
