package com.matchbook.api.dto;

import com.matchbook.model.OrderBookSnapshot;
import com.matchbook.model.RestingOrder;
import java.util.List;

public record OrderBookResponse(
        List<RestingOrder> bids,
        List<RestingOrder> asks
) {
    public static OrderBookResponse from(OrderBookSnapshot snapshot) {
        return new OrderBookResponse(
                snapshot.bids(),
                snapshot.asks()
        );
    }
}