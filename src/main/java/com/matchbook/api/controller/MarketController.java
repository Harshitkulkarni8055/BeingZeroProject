package com.matchbook.api.controller;

import com.matchbook.api.dto.MarketSummaryResponse;
import com.matchbook.api.service.MatchingEngineService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/market")
public class MarketController {

    private final MatchingEngineService service;

    public MarketController(MatchingEngineService service) {
        this.service = service;
    }

    @GetMapping("/best-prices")
    public MarketSummaryResponse getBestPrices() {
        return service.getMarketSummary();
    }
}