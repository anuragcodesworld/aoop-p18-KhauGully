package com.khaugully.service;

/** Observer. Listeners must be quick and must not throw; OrderService isolates a misbehaving one anyway. */
@FunctionalInterface
public interface OrderListener {
    void onEvent(OrderEvent event);
}
