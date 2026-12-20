package com.khaugully.domain;

import com.khaugully.domain.EntityId.OrderId;
import com.khaugully.failure.IllegalTransitionException;
import com.khaugully.failure.InvalidInputException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * An order from exactly one restaurant.
 *
 * <p>Invariants: at least one line; status only moves along {@link OrderStatus} edges;
 * PICKED_UP requires an assigned partner; the timeline's last entry always equals the status;
 * an order is rated at most once, and only after DELIVERED.
 * Thread-safety: identity and lines immutable; status, partner, rated, timeline GUARDED by {@code this}.
 */
public final class Order {

    public record Line(MenuItem item, int quantity) {
        public Line {
            Objects.requireNonNull(item, "item");
            if (quantity <= 0) throw new InvalidInputException("Quantity must be positive for " + item.name());
        }
        public Money total() { return item.price().times(quantity); }
    }

    public record StatusChange(OrderStatus status, Instant at) {}

    private final OrderId id;
    private final Customer customer;
    private final Restaurant restaurant;
    private final List<Line> lines;
    private final Money deliveryFee;

    private OrderStatus status;                 // guarded by this
    private DeliveryPartner partner;            // guarded by this
    private boolean rated;                      // guarded by this
    private final List<StatusChange> timeline;  // guarded by this

    private Order(OrderId id, Customer customer, Restaurant restaurant, List<Line> lines, Money fee,
                  OrderStatus status, DeliveryPartner partner, boolean rated, List<StatusChange> timeline) {
        if (lines == null || lines.isEmpty()) throw new InvalidInputException("An order needs at least one item");
        this.id = Objects.requireNonNull(id);
        this.customer = Objects.requireNonNull(customer);
        this.restaurant = Objects.requireNonNull(restaurant);
        this.lines = List.copyOf(lines);        // defensive copy
        this.deliveryFee = Objects.requireNonNull(fee);
        this.status = status;
        this.partner = partner;
        this.rated = rated;
        this.timeline = new ArrayList<>(timeline);
    }

    /** A brand-new order, status PLACED. */
    public static Order place(OrderId id, Customer c, Restaurant r, List<Line> lines, Money fee, Instant now) {
        return new Order(id, c, r, lines, fee, OrderStatus.PLACED, null, false,
                List.of(new StatusChange(OrderStatus.PLACED, now)));
    }

    /** Rebuilds an order from storage; refuses a history that contradicts the status. */
    public static Order restore(OrderId id, Customer c, Restaurant r, List<Line> lines, Money fee,
                                OrderStatus status, DeliveryPartner partner, boolean rated,
                                List<StatusChange> timeline) {
        if (timeline.isEmpty() || timeline.get(timeline.size() - 1).status() != status)
            throw new InvalidInputException("Timeline of " + id + " does not end in status " + status);
        return new Order(id, c, r, lines, fee, status, partner, rated, timeline);
    }

    // ---- behaviour (tell, don't ask) ----

    public synchronized void transitionTo(OrderStatus next, Instant at) {
        if (!status.canMoveTo(next))
            throw new IllegalTransitionException("Order %s: cannot move from %s to %s".formatted(id, status, next));
        if (next == OrderStatus.PICKED_UP && partner == null)
            throw new IllegalTransitionException("Order %s: no delivery partner assigned yet".formatted(id));
        status = next;
        timeline.add(new StatusChange(next, at));
    }

    /** Atomic "take the next normal step" - no check-then-act gap between reading and writing status. */
    public synchronized OrderStatus advance(Instant at) {
        OrderStatus next = status.happyPathNext().orElseThrow(() ->
                new IllegalTransitionException("Order %s is already %s".formatted(id, status)));
        transitionTo(next, at);
        return next;
    }

    public synchronized void assignPartner(DeliveryPartner p) {
        if (status.isTerminal())
            throw new IllegalTransitionException("Order %s is already %s".formatted(id, status));
        if (partner != null)
            throw new IllegalTransitionException("Order %s already has a partner".formatted(id));
        partner = Objects.requireNonNull(p);
    }

    public synchronized void markRated() {
        if (status != OrderStatus.DELIVERED) throw new InvalidInputException("Only delivered orders can be rated");
        if (rated) throw new InvalidInputException("Order " + id + " is already rated");
        rated = true;
    }

    public Money subtotal() { return lines.stream().map(Line::total).reduce(Money.ZERO, Money::plus); }
    public Money total()    { return subtotal().plus(deliveryFee); }

    // ---- read access ----
    public OrderId id()                { return id; }
    public Customer customer()         { return customer; }
    public Restaurant restaurant()     { return restaurant; }
    public List<Line> lines()          { return lines; }
    public Money deliveryFee()         { return deliveryFee; }
    public synchronized OrderStatus status()               { return status; }
    public synchronized Optional<DeliveryPartner> partner(){ return Optional.ofNullable(partner); }
    public synchronized boolean isRated()                  { return rated; }
    public synchronized List<StatusChange> timeline()      { return List.copyOf(timeline); }

    @Override public String toString() { return "Order " + id + " [" + status() + "]"; }
}
