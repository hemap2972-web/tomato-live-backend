package com.tomatolive.tomato_live;

import com.tomatolive.tomato_live.order.OrderStatus;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TomatoLiveApplicationTests {

    @Test
    void testOrderStateMachineTransitions() {
        // Cannot accept an unpaid order
        assertFalse(OrderStatus.PLACED.canTransitionTo(OrderStatus.ACCEPTED, false));
        // Can accept once paid
        assertTrue(OrderStatus.PLACED.canTransitionTo(OrderStatus.ACCEPTED, true));
        // Cannot skip from PLACED directly to DELIVERED
        assertFalse(OrderStatus.PLACED.canTransitionTo(OrderStatus.DELIVERED, true));
        // Valid forward flow
        assertTrue(OrderStatus.ACCEPTED.canTransitionTo(OrderStatus.READY, true));
        assertTrue(OrderStatus.READY.canTransitionTo(OrderStatus.PICKED_UP, true));
        assertTrue(OrderStatus.PICKED_UP.canTransitionTo(OrderStatus.DELIVERED, true));
        // Cannot cancel once READY
        assertFalse(OrderStatus.READY.canTransitionTo(OrderStatus.CANCELLED, true));
    }
}
