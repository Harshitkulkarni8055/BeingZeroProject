package com.matchbook.api.controller;

import com.matchbook.api.dto.TradeResponse;
import com.matchbook.api.service.MatchingEngineService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/trades")
public class TradeController {

    private final MatchingEngineService service;

    public TradeController(MatchingEngineService service) {
        this.service = service;
    }

    @GetMapping
    public List<TradeResponse> getTrades() {
        return service.getTrades();
    }
}