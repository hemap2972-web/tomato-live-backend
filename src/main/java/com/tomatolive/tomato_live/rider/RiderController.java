package com.tomatolive.tomato_live.rider;

import com.tomatolive.tomato_live.auth.User;
import com.tomatolive.tomato_live.auth.UserRepository;
import com.tomatolive.tomato_live.dispatch.DispatchOffer;
import com.tomatolive.tomato_live.dispatch.DispatchOfferRepository;
import com.tomatolive.tomato_live.dispatch.OfferStatus;
import com.tomatolive.tomato_live.order.Order;
import com.tomatolive.tomato_live.order.OrderRepository;
import com.tomatolive.tomato_live.tracking.TrackingController;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/riders")
public class RiderController {

    private final UserRepository userRepo;
    private final OrderRepository orderRepo;
    private final DispatchOfferRepository offerRepo;
    private final StringRedisTemplate redisTemplate;
    private final TrackingController trackingController;

    public RiderController(UserRepository userRepo, OrderRepository orderRepo,
                           DispatchOfferRepository offerRepo, StringRedisTemplate redisTemplate,
                           TrackingController trackingController) {
        this.userRepo = userRepo;
        this.orderRepo = orderRepo;
        this.offerRepo = offerRepo;
        this.redisTemplate = redisTemplate;
        this.trackingController = trackingController;
    }

    public record LocationRequest(double lat, double lng) {}
    public record OfferItem(String offer_id, String order_id) {}
    public record OffersResponse(List<OfferItem> offers) {}

    @PostMapping("/{id}/location")
    public Map<String, Object> updateLocation(@PathVariable String id, @RequestBody LocationRequest req) {
        User rider = userRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rider not found"));

        rider.setLat(req.lat());
        rider.setLng(req.lng());
        userRepo.save(rider);

        // Update Redis GEO and reset 60s heartbeat TTL
        redisTemplate.opsForGeo().add("riders:geo", new Point(req.lng(), req.lat()), id);
        redisTemplate.opsForValue().set("rider:online:" + id, "1", Duration.ofSeconds(60));

        // Broadcast live coordinates & simple ETA to any active orders for this rider
        for (Order o : orderRepo.findAll()) {
            if (id.equals(o.getRiderId())) {
                trackingController.broadcastUpdate(o.getId(), Map.of(
                        "order_id", o.getId(),
                        "status", o.getStatus().name(),
                        "rider_lat", req.lat(),
                        "rider_lng", req.lng(),
                        "eta_minutes", 8
                ));
            }
        }

        return Map.of("status", "ok", "rider_id", id);
    }

    @GetMapping("/{id}/offers")
    public OffersResponse getOffers(@PathVariable String id) {
        List<OfferItem> activeOffers = offerRepo
                .findByRiderIdAndStatusAndExpiresAtAfter(id, OfferStatus.PENDING, Instant.now())
                .stream()
                .map(o -> new OfferItem(o.getId(), o.getOrderId()))
                .toList();
        return new OffersResponse(activeOffers);
    }

    @PostMapping("/{id}/offers/{offerId}/accept")
    @Transactional
    public Map<String, Object> acceptOffer(@PathVariable String id, @PathVariable String offerId) {
        String lockKey = "lock:offer:accept:" + offerId;
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", Duration.ofSeconds(5));
        if (!Boolean.TRUE.equals(locked)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Offer is currently being processed");
        }

        try {
            DispatchOffer offer = offerRepo.findById(offerId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found"));

            if (!offer.getRiderId().equals(id)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Offer belongs to another rider");
            }
            if (offer.getStatus() != OfferStatus.PENDING || offer.getExpiresAt().isBefore(Instant.now())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Offer expired or already handled");
            }

            User rider = userRepo.findById(id).orElseThrow();
            if (rider.getActiveOrdersCount() >= rider.getMaxCapacity()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Rider capacity exceeded");
            }

            Order order = orderRepo.findById(offer.getOrderId()).orElseThrow();
            if (order.getRiderId() != null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Order already assigned to a rider");
            }

            offer.setStatus(OfferStatus.ACCEPTED);
            offerRepo.save(offer);

            order.setRiderId(id);
            orderRepo.save(order);

            rider.setActiveOrdersCount(rider.getActiveOrdersCount() + 1);
            userRepo.save(rider);

            trackingController.broadcastUpdate(order.getId(), Map.of(
                    "order_id", order.getId(),
                    "status", order.getStatus().name(),
                    "rider_id", id,
                    "eta_minutes", 12
            ));

            return Map.of("status", "accepted", "order_id", order.getId(), "rider_id", id);
        } finally {
            redisTemplate.delete(lockKey);
        }
    }
}
