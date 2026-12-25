package com.matchbook.api.controller;

import com.matchbook.api.dto.OrderBookResponse;
import com.matchbook.api.service.MatchingEngineService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orderbook")
public class OrderBookController {

    private final MatchingEngineService service;

    public OrderBookController(MatchingEngineService service) {
        this.service = service;
    }

    @GetMapping
    public OrderBookResponse getOrderBook() {
        return service.getOrderBook();
    }
}