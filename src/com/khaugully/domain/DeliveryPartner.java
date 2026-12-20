package com.khaugully.domain;

import com.khaugully.domain.EntityId.PartnerId;

/**
 * Invariant: a partner is AVAILABLE or BUSY, never both, and reserving is atomic.
 * Thread-safety: availability is GUARDED by {@code this}.
 */
public final class DeliveryPartner extends Person<PartnerId> implements Rateable {

    public enum Availability { AVAILABLE, BUSY }

    private Availability availability = Availability.AVAILABLE;   // guarded by this
    private final RatingBook ratings = new RatingBook();

    public DeliveryPartner(PartnerId id, String name, Location location) { super(id, name, location); }

    /** Atomic check-and-set: of two racing threads exactly one gets true. */
    public synchronized boolean tryReserve() {
        if (availability != Availability.AVAILABLE) return false;
        availability = Availability.BUSY;
        return true;
    }

    /** Frees the partner at {@code where} (after delivery: the customer's door). */
    public synchronized void release(Location where) {
        moveTo(where);
        availability = Availability.AVAILABLE;
    }

    public synchronized boolean isAvailable()        { return availability == Availability.AVAILABLE; }
    public synchronized Availability availability()  { return availability; }

    @Override public RatingBook ratings() { return ratings; }
    @Override public String role()        { return "Partner"; }
}
