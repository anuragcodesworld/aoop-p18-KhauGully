package com.khaugully.domain;

import com.khaugully.failure.InvalidInputException;

/** A point on a city grid; one unit = 1 km. Immutable value object. */
public record Location(double x, double y) {
    public Location {
        if (!Double.isFinite(x) || !Double.isFinite(y))
            throw new InvalidInputException("Coordinates must be finite numbers");
    }

    public double distanceTo(Location other) { return Math.hypot(x - other.x, y - other.y); }
}
