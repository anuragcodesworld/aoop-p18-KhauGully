package com.khaugully.domain;

import com.khaugully.failure.InvalidInputException;

/** Invariant: 1 to 5 stars. An invalid Rating cannot exist, so no later code re-checks it. */
public record Rating(int stars) {
    public Rating {
        if (stars < 1 || stars > 5)
            throw new InvalidInputException("Rating must be between 1 and 5, got " + stars);
    }
}
