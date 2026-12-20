package com.khaugully.persistence;

import com.khaugully.domain.Customer;
import com.khaugully.domain.DeliveryPartner;
import com.khaugully.domain.EntityId.CustomerId;
import com.khaugully.domain.EntityId.OrderId;
import com.khaugully.domain.EntityId.PartnerId;
import com.khaugully.domain.EntityId.RestaurantId;
import com.khaugully.domain.Order;
import com.khaugully.domain.Restaurant;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * All in-memory state of the platform. Thread-safety category: every map is a ConcurrentHashMap
 * (safe publication + atomic puts); id counters are atomics. The entities inside guard themselves.
 */
public final class PlatformData {
    private final Map<RestaurantId, Restaurant> restaurants = new ConcurrentHashMap<>();
    private final Map<CustomerId, Customer> customers = new ConcurrentHashMap<>();
    private final Map<PartnerId, DeliveryPartner> partners = new ConcurrentHashMap<>();
    private final Map<OrderId, Order> orders = new ConcurrentHashMap<>();
    private final Map<Character, AtomicLong> counters = new ConcurrentHashMap<>();

    public Map<RestaurantId, Restaurant> restaurants()  { return restaurants; }
    public Map<CustomerId, Customer> customers()        { return customers; }
    public Map<PartnerId, DeliveryPartner> partners()   { return partners; }
    public Map<OrderId, Order> orders()                 { return orders; }

    public RestaurantId nextRestaurantId() { return RestaurantId.of(next('R')); }
    public CustomerId nextCustomerId()     { return CustomerId.of(next('C')); }
    public PartnerId nextPartnerId()       { return PartnerId.of(next('P')); }
    public OrderId nextOrderId()           { return OrderId.of(next('O')); }

    private long next(char prefix) { return counters.computeIfAbsent(prefix, k -> new AtomicLong()).incrementAndGet(); }

    /** Sorted snapshot for saving. */
    Map<Character, Long> counterSnapshot() {
        Map<Character, Long> out = new TreeMap<>();
        counters.forEach((k, v) -> out.put(k, v.get()));
        return out;
    }

    void restoreCounter(char prefix, long value) { counters.put(prefix, new AtomicLong(value)); }
}
