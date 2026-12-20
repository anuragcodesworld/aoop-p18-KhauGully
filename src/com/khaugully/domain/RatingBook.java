package com.khaugully.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

/** Thread-safety category: GUARDED by {@code this}. Ratings are append-only. */
public final class RatingBook {
    private final List<Rating> ratings = new ArrayList<>();   // guarded by this

    public synchronized void add(Rating r)        { ratings.add(r); }
    public synchronized int count()               { return ratings.size(); }
    public synchronized OptionalDouble average()  { return ratings.stream().mapToInt(Rating::stars).average(); }
    /** Defensive copy: callers can never reach the internal list. */
    public synchronized List<Integer> stars()     { return ratings.stream().map(Rating::stars).toList(); }
}
