package com.tomatolive.tomato_live.order;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepo;
    private final StringRedisTemplate redisTemplate;

    public OrderService(OrderRepository orderRepo, StringRedisTemplate redisTemplate) {
        this.orderRepo = orderRepo;
        this.redisTemplate = redisTemplate;
    }

    @Transactional
    public Order createOrder(String idempotencyKey, String customerId, String restaurantId, BigDecimal total) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key header is required");
        }
        return orderRepo.findByIdempotencyKey(idempotencyKey)
                .orElseGet(() -> orderRepo.save(
                        new Order(UUID.randomUUID().toString(), idempotencyKey, customerId, restaurantId, total)
                ));
    }

    @Transactional
    public Order updateStatus(String orderId, OrderStatus nextStatus) {
        Order order = orderRepo.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        if (!order.getStatus().canTransitionTo(nextStatus, order.isPaid())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot transition from " + order.getStatus() + " to " + nextStatus + " (paid=" + order.isPaid() + ")");
        }

        order.setStatus(nextStatus);
        Order saved = orderRepo.save(order);

        if (nextStatus == OrderStatus.READY) {
            redisTemplate.opsForList().leftPush("dispatch:queue", saved.getId());
        }
        return saved;
    }

    @Transactional
    public void markPaymentSucceeded(String orderId) {
        Order order = orderRepo.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        order.setPaid(true);
        orderRepo.save(order);
    }

    public Order getOrder(String orderId) {
        return orderRepo.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }
}
