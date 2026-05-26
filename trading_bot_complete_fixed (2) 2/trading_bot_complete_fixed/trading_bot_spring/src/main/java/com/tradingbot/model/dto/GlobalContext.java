package com.tradingbot.model.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder(toBuilder = true)
public class GlobalContext {
    private double        indiaVix;
    private double        usdInr;
    private double        crudeOil;
    private double        gold;
    private double        dowFutures;
    private double        nasdaqFutures;
    private double        fiiNet;
    private double        diiNet;
    private LocalDateTime timestamp;
}
