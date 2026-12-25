package com.matchbook.api.dto;

import java.util.OptionalInt;

public record MarketSummaryResponse(
        Integer bestBid,
        Integer bestAsk
) {
    public static MarketSummaryResponse from(
            OptionalInt bestBid,
            OptionalInt bestAsk
    ) {
        return new MarketSummaryResponse(
                bestBid.isPresent() ? bestBid.getAsInt() : null,
                bestAsk.isPresent() ? bestAsk.getAsInt() : null
        );
    }
}