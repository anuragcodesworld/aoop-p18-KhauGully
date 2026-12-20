package com.khaugully.domain;

import com.khaugully.util.Validate;
import java.util.Objects;

/**
 * Shared identity of people on the platform. Sealed: only Customer and DeliveryPartner exist.
 * Generic in the id type, so a Customer carries a CustomerId and a partner a PartnerId.
 * Thread-safety: id and name are immutable; location is GUARDED by {@code this}.
 */
public abstract sealed class Person<I extends EntityId> permits Customer, DeliveryPartner {
    private final I id;
    private final String name;
    private Location location;                      // guarded by this

    protected Person(I id, String name, Location location) {
        this.id = Objects.requireNonNull(id, "id");
        this.name = Validate.notBlank(name, "Name");
        this.location = Objects.requireNonNull(location, "location");
    }

    public abstract String role();

    public final I id()                          { return id; }
    public final String name()                   { return name; }
    public final synchronized Location location(){ return location; }
    protected final synchronized void moveTo(Location l) { this.location = Objects.requireNonNull(l, "location"); }

    @Override public String toString() { return "%s %s (%s)".formatted(role(), name, id); }
}
