package com.matchbook.api.controller;

import com.matchbook.api.dto.OrderRequest;
import com.matchbook.api.dto.OrderResponse;
import com.matchbook.api.service.MatchingEngineService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final MatchingEngineService service;

    public OrderController(MatchingEngineService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> submitOrder(
            @Valid @RequestBody OrderRequest request) {

        OrderResponse response = service.submitOrder(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @DeleteMapping("/{id}")
public ResponseEntity<Map<String, Object>> cancelOrder(
        @PathVariable("id") long id) {

    boolean cancelled = service.cancelOrder(id);

    if (!cancelled) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of(
                        "success", false,
                        "message", "Order not found or cannot be cancelled"
                ));
    }

    return ResponseEntity.ok(Map.of(
            "success", true,
            "message", "Order cancelled successfully"
    ));
    }
}