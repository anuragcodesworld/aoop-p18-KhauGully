package com.khaugully.domain;

import java.util.OptionalDouble;

/** Role interface: anything that can be rated gets the behaviour through default methods. */
public interface Rateable {
    RatingBook ratings();

    default void rate(Rating rating)        { ratings().add(rating); }
    default OptionalDouble averageRating()  { return ratings().average(); }
}
