package com.matchbook.api.dto;

import com.matchbook.model.OrderSide;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record OrderRequest(

        @Positive(message = "Order ID must be positive")
        long id,

        @NotNull(message = "Order side must be BUY or SELL")
        OrderSide side,

        @Positive(message = "Price must be greater than zero")
        int price,

        @Positive(message = "Quantity must be greater than zero")
        int quantity

) {}