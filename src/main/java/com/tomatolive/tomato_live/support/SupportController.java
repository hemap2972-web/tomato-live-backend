package com.tomatolive.tomato_live.support;

import com.tomatolive.tomato_live.auth.User;
import com.tomatolive.tomato_live.auth.UserRepository;
import com.tomatolive.tomato_live.dispatch.DispatchOfferRepository;
import com.tomatolive.tomato_live.dispatch.OfferStatus;
import com.tomatolive.tomato_live.order.Order;
import com.tomatolive.tomato_live.order.OrderRepository;
import com.tomatolive.tomato_live.order.OrderStatus;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/support")
public class SupportController {

    private final OrderRepository orderRepo;
    private final UserRepository userRepo;
    private final DispatchOfferRepository offerRepo;
    private final StringRedisTemplate redisTemplate;

    public SupportController(OrderRepository orderRepo, UserRepository userRepo,
                             DispatchOfferRepository offerRepo, StringRedisTemplate redisTemplate) {
        this.orderRepo = orderRepo;
        this.userRepo = userRepo;
        this.offerRepo = offerRepo;
        this.redisTemplate = redisTemplate;
    }

    public record SupportRequest(String order_id, String question) {}
    public record SupportResponse(String order_id, String answer, String delay_classification, Map<String, Object> facts) {}

    @PostMapping("/ask")
    public SupportResponse askSupport(@RequestBody SupportRequest req) {
        if (req.order_id() == null || req.order_id().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "order_id is required");
        }

        Order order = orderRepo.findById(req.order_id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        long minutesElapsed = Duration.between(order.getCreatedAt(), Instant.now()).toMinutes();
        boolean hasPendingOffer = offerRepo.existsByOrderIdAndStatus(order.getId(), OfferStatus.PENDING);

        String delayReason = classifyDelay(order, minutesElapsed, hasPendingOffer);
        String answer = buildGroundedAnswer(order, minutesElapsed, delayReason);

        Map<String, Object> facts = Map.of(
                "status", order.getStatus().name(),
                "paid", order.isPaid(),
                "rider_assigned", order.getRiderId() != null,
                "minutes_since_placed", minutesElapsed,
                "pending_offer", hasPendingOffer
        );

        return new SupportResponse(order.getId(), answer, delayReason, facts);
    }

    private String classifyDelay(Order order, long minutesElapsed, boolean hasPendingOffer) {
        if (!order.isPaid() && order.getStatus() == OrderStatus.PLACED) {
            return "AWAITING_PAYMENT";
        }
        if (order.getStatus() == OrderStatus.ACCEPTED && minutesElapsed > 15) {
            return "KITCHEN_PREP_DELAY";
        }
        if (order.getStatus() == OrderStatus.READY && order.getRiderId() == null) {
            return hasPendingOffer ? "AWAITING_RIDER_ACCEPTANCE" : "NO_AVAILABLE_RIDER";
        }
        if (order.getStatus() == OrderStatus.PICKED_UP && minutesElapsed > 30) {
            return "TRANSIT_DELAY";
        }
        return "ON_TRACK";
    }

    private String buildGroundedAnswer(Order order, long minutesElapsed, String delayReason) {
        String base = "Your order (" + order.getId() + ") is currently " + order.getStatus() +
                " (placed " + minutesElapsed + " minute(s) ago). ";

        return switch (delayReason) {
            case "AWAITING_PAYMENT" -> base + "Payment confirmation is still pending before the restaurant can accept it.";
            case "KITCHEN_PREP_DELAY" -> base + "The restaurant is still preparing your food, which is taking slightly longer than usual.";
            case "AWAITING_RIDER_ACCEPTANCE" -> base + "Your food is ready and we have sent a delivery offer to a nearby rider.";
            case "NO_AVAILABLE_RIDER" -> base + "Your food is ready and queued in our dispatch system for the next free rider nearby.";
            case "TRANSIT_DELAY" -> {
                User rider = order.getRiderId() != null ? userRepo.findById(order.getRiderId()).orElse(null) : null;
                boolean online = rider != null && Boolean.TRUE.equals(redisTemplate.hasKey("rider:online:" + rider.getId()));
                yield base + "Your rider is on the way" + (online ? " with active GPS tracking." : " (last GPS ping was over 60s ago).");
            }
            default -> base + "Everything is progressing normally.";
        };
    }
}
