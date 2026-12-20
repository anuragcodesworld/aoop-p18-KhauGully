package com.khaugully.domain;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * The order lifecycle as an honest state machine. The transition table is TOTAL: the switch
 * expression has no default, so adding a constant without defining its moves does not compile.
 */
public enum OrderStatus {
    PLACED, CONFIRMED, PREPARING, PICKED_UP, DELIVERED, CANCELLED;

    public Set<OrderStatus> allowedNext() {
        return switch (this) {
            case PLACED    -> EnumSet.of(CONFIRMED, CANCELLED);
            case CONFIRMED -> EnumSet.of(PREPARING, CANCELLED);
            case PREPARING -> EnumSet.of(PICKED_UP);
            case PICKED_UP -> EnumSet.of(DELIVERED);
            case DELIVERED, CANCELLED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public boolean canMoveTo(OrderStatus next) { return allowedNext().contains(next); }
    public boolean isTerminal()                { return allowedNext().isEmpty(); }

    /** The normal forward step (never CANCELLED). */
    public Optional<OrderStatus> happyPathNext() {
        return switch (this) {
            case PLACED    -> Optional.of(CONFIRMED);
            case CONFIRMED -> Optional.of(PREPARING);
            case PREPARING -> Optional.of(PICKED_UP);
            case PICKED_UP -> Optional.of(DELIVERED);
            case DELIVERED, CANCELLED -> Optional.empty();
        };
    }
}
