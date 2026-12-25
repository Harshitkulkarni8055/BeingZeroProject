package com.matchbook.api.service;

import com.matchbook.api.dto.MarketSummaryResponse;
import com.matchbook.api.dto.OrderBookResponse;
import com.matchbook.api.dto.OrderRequest;
import com.matchbook.api.dto.OrderResponse;
import com.matchbook.api.dto.TradeResponse;
import com.matchbook.engine.MatchingEngine;
import com.matchbook.model.Order;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class MatchingEngineService {

    private final MatchingEngine engine;
    private long nextTimestamp = 1;

    public MatchingEngineService(MatchingEngine engine) {
        this.engine = engine;
    }

    public synchronized OrderResponse submitOrder(OrderRequest request) {

        Order order = new Order(
                request.id(),
                request.side(),
                request.price(),
                request.quantity(),
                nextTimestamp++
        );

        engine.submit(order);

        return OrderResponse.from(order);
    }

    public synchronized boolean cancelOrder(long orderId) {
        return engine.cancel(orderId);
    }

    public synchronized OrderBookResponse getOrderBook() {
        return OrderBookResponse.from(engine.orderBook());
    }

    public synchronized List<TradeResponse> getTrades() {
        return engine.trades()
                .stream()
                .map(TradeResponse::from)
                .toList();
    }

    public synchronized MarketSummaryResponse getMarketSummary() {
        return MarketSummaryResponse.from(
                engine.bestBid(),
                engine.bestAsk()
        );
    }
}