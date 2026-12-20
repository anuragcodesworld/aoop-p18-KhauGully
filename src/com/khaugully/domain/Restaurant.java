package com.khaugully.domain;

import com.khaugully.domain.EntityId.RestaurantId;
import com.khaugully.failure.InvalidInputException;
import com.khaugully.util.Validate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Thread-safety: id/name/location immutable; the menu is GUARDED by {@code this}. */
public final class Restaurant implements Rateable {
    private final RestaurantId id;
    private final String name;
    private final Location location;
    private final Map<String, MenuItem> menu = new LinkedHashMap<>();   // guarded by this; keeps menu order
    private final RatingBook ratings = new RatingBook();

    public Restaurant(RestaurantId id, String name, Location location) {
        this.id = Objects.requireNonNull(id, "id");
        this.name = Validate.notBlank(name, "Restaurant name");
        this.location = Objects.requireNonNull(location, "location");
    }

    public synchronized void addMenuItem(MenuItem item) {
        if (menu.putIfAbsent(key(item.name()), item) != null)
            throw new InvalidInputException("Duplicate menu item: " + item.name());
    }

    public synchronized Optional<MenuItem> findItem(String name) {
        return Optional.ofNullable(menu.get(key(name)));
    }

    /** Immutable snapshot, in insertion order. */
    public synchronized List<MenuItem> menu() { return List.copyOf(menu.values()); }

    private static String key(String name) { return Validate.notBlank(name, "Item name").toLowerCase(); }

    public RestaurantId id()      { return id; }
    public String name()          { return name; }
    public Location location()    { return location; }
    @Override public RatingBook ratings() { return ratings; }
    @Override public String toString()    { return "%s (%s)".formatted(name, id); }
}
