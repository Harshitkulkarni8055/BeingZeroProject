package com.matchbook.api.dto;

import com.matchbook.model.Order;
import com.matchbook.model.OrderSide;
import com.matchbook.model.OrderStatus;

public record OrderResponse(
        long id,
        OrderSide side,
        int price,
        int originalQuantity,
        int remainingQuantity,
        OrderStatus status
) {
    public static OrderResponse from(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getSide(),
                order.getPrice(),
                order.getOriginalQuantity(),
                order.getRemainingQuantity(),
                order.getStatus()
        );
    }
}