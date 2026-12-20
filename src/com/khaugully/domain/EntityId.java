package com.khaugully.domain;

import com.khaugully.util.Validate;

/**
 * Typed ids: an OrderId can never be passed where a PartnerId is expected - the compiler refuses.
 * Sealed, so the set of id kinds is closed. Records give value-based equals/hashCode for free,
 * which makes every id a safe map key.
 */
public sealed interface EntityId {
    String value();

    record OrderId(String value) implements EntityId {
        public OrderId { value = Validate.id(value, 'O', "order id"); }
        public static OrderId of(long n) { return new OrderId("O" + n); }
        @Override public String toString() { return value; }
    }

    record RestaurantId(String value) implements EntityId {
        public RestaurantId { value = Validate.id(value, 'R', "restaurant id"); }
        public static RestaurantId of(long n) { return new RestaurantId("R" + n); }
        @Override public String toString() { return value; }
    }

    record CustomerId(String value) implements EntityId {
        public CustomerId { value = Validate.id(value, 'C', "customer id"); }
        public static CustomerId of(long n) { return new CustomerId("C" + n); }
        @Override public String toString() { return value; }
    }

    record PartnerId(String value) implements EntityId {
        public PartnerId { value = Validate.id(value, 'P', "partner id"); }
        public static PartnerId of(long n) { return new PartnerId("P" + n); }
        @Override public String toString() { return value; }
    }
}
