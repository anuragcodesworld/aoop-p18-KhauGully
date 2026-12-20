package com.khaugully.pricing;

import com.khaugully.domain.Money;
import java.time.LocalTime;

/**
 * Contract: given a non-negative, finite distance and the local order time, returns the delivery
 * fee. Pure: same inputs, same output, no side effects, never null, never negative.
 * A functional interface, so a strategy can also be written as a lambda.
 */
@FunctionalInterface
public interface PricingStrategy {
    Money deliveryFee(double distanceKm, LocalTime orderTime);
}
