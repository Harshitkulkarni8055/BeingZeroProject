package com.matchbook.api.dto;

import com.matchbook.model.Trade;

public record TradeResponse(
        long buyOrderId,
        long sellOrderId,
        int price,
        int quantity
) {
    public static TradeResponse from(Trade trade) {
        return new TradeResponse(
                trade.buyOrderId(),
                trade.sellOrderId(),
                trade.price(),
                trade.quantity()
        );
    }
}