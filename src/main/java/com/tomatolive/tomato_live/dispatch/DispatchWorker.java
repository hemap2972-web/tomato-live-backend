package com.tomatolive.tomato_live.dispatch;

import com.tomatolive.tomato_live.auth.User;
import com.tomatolive.tomato_live.auth.UserRepository;
import com.tomatolive.tomato_live.order.Order;
import com.tomatolive.tomato_live.order.OrderRepository;
import com.tomatolive.tomato_live.order.OrderStatus;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
public class DispatchWorker {

    private final StringRedisTemplate redisTemplate;
    private final OrderRepository orderRepo;
    private final UserRepository userRepo;
    private final DispatchOfferRepository offerRepo;

    public DispatchWorker(StringRedisTemplate redisTemplate, OrderRepository orderRepo,
                          UserRepository userRepo, DispatchOfferRepository offerRepo) {
        this.redisTemplate = redisTemplate;
        this.orderRepo = orderRepo;
        this.userRepo = userRepo;
        this.offerRepo = offerRepo;
    }

    @Scheduled(fixedDelay = 250)
    public void pollDispatchQueue() {
        String orderId = redisTemplate.opsForList().rightPop("dispatch:queue");
        if (orderId != null) {
            assignNearestRider(orderId);
        }
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void expireTimedOutOffers() {
        List<DispatchOffer> expired = offerRepo.findByStatusAndExpiresAtBefore(OfferStatus.PENDING, Instant.now());
        for (DispatchOffer offer : expired) {
            offer.setStatus(OfferStatus.EXPIRED);
            offerRepo.save(offer);
            redisTemplate.opsForList().leftPush("dispatch:queue", offer.getOrderId());
        }
    }

    @Transactional
    public void assignNearestRider(String orderId) {
        String lockKey = "lock:dispatch:order:" + orderId;
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", Duration.ofSeconds(10));
        if (!Boolean.TRUE.equals(locked)) return;

        try {
            Order order = orderRepo.findById(orderId).orElse(null);
            if (order == null || order.getStatus() != OrderStatus.READY || order.getRiderId() != null) return;
            if (offerRepo.existsByOrderIdAndStatus(orderId, OfferStatus.PENDING)) return;

            User restaurant = userRepo.findById(order.getRestaurantId()).orElseThrow();
            GeoResults<RedisGeoCommands.GeoLocation<String>> nearby = redisTemplate.opsForGeo().radius(
                    "riders:geo",
                    new Circle(new Point(restaurant.getLng(), restaurant.getLat()), new Distance(10, Metrics.KILOMETERS)),
                    RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs().sortAscending()
            );

            if (nearby == null) {
                redisTemplate.opsForList().leftPush("dispatch:queue", orderId);
                return;
            }

            for (GeoResult<RedisGeoCommands.GeoLocation<String>> result : nearby) {
                String riderId = result.getContent().getName();
                if (!Boolean.TRUE.equals(redisTemplate.hasKey("rider:online:" + riderId))) continue;
                if (offerRepo.existsByOrderIdAndRiderId(orderId, riderId)) continue;

                User rider = userRepo.findById(riderId).orElse(null);
                if (rider == null || rider.getActiveOrdersCount() >= rider.getMaxCapacity()) continue;

                DispatchOffer offer = new DispatchOffer(
                        UUID.randomUUID().toString(),
                        orderId,
                        riderId,
                        OfferStatus.PENDING,
                        Instant.now().plusSeconds(30)
                );
                offerRepo.save(offer);
                return;
            }

            redisTemplate.opsForList().leftPush("dispatch:queue", orderId);
        } finally {
            redisTemplate.delete(lockKey);
        }
    }
}
