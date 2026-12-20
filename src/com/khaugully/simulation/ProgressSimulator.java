package com.khaugully.simulation;

import com.khaugully.domain.EntityId.OrderId;
import java.time.Duration;

/** SEAM: the console (Anup) starts simulations through this interface; Jaivardhan implements it with threads. */
public interface ProgressSimulator extends AutoCloseable {
    /** Moves the order forward one step per {@code step} in the background until it reaches a final status. */
    void start(OrderId id, Duration step);

    @Override void close();
}
