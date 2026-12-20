package com.khaugully.simulation;

import com.khaugully.domain.EntityId.OrderId;
import com.khaugully.domain.OrderStatus;

/**
 * Role interface (interface segregation): the simulator needs only these two operations, so it
 * depends on this port rather than on the whole OrderService. It can be tested with a fake.
 */
public interface ProgressPort {
    /** Moves the order one normal step forward and returns the new status. */
    OrderStatus advance(OrderId id);
    OrderStatus statusOf(OrderId id);
}
