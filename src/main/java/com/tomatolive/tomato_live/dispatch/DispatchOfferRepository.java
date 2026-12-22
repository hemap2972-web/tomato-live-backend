package com.tomatolive.tomato_live.dispatch;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;

public interface DispatchOfferRepository extends JpaRepository<DispatchOffer, String> {
    List<DispatchOffer> findByRiderIdAndStatusAndExpiresAtAfter(String riderId, OfferStatus status, Instant now);
    List<DispatchOffer> findByStatusAndExpiresAtBefore(OfferStatus status, Instant now);
    boolean existsByOrderIdAndStatus(String orderId, OfferStatus status);
    boolean existsByOrderIdAndRiderId(String orderId, String riderId);
}
