package com.tomatolive.tomato_live.order;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    public record CreateOrderRequest(String restaurant_id, BigDecimal total) {}
    public record StatusRequest(OrderStatus status) {}
    public record OrderResponse(String id, OrderStatus status, BigDecimal total, boolean paid, String rider_id) {
        public static OrderResponse from(Order o) {
            return new OrderResponse(o.getId(), o.getStatus(), o.getTotal(), o.isPaid(), o.getRiderId());
        }
    }

    @PostMapping
    public OrderResponse createOrder(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody CreateOrderRequest req,
            Authentication auth) {
        String customerId = auth.getName();
        BigDecimal total = req.total() != null ? req.total() : BigDecimal.valueOf(250);
        return OrderResponse.from(orderService.createOrder(idempotencyKey, customerId, req.restaurant_id(), total));
    }

    @PostMapping("/{id}/status")
    public OrderResponse updateStatus(@PathVariable String id, @RequestBody StatusRequest req) {
        return OrderResponse.from(orderService.updateStatus(id, req.status()));
    }

    @GetMapping("/{id}")
    public OrderResponse getOrder(@PathVariable String id) {
        return OrderResponse.from(orderService.getOrder(id));
    }
}
