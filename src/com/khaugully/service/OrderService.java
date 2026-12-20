package com.khaugully.service;

import com.khaugully.dispatch.Dispatcher;
import com.khaugully.domain.Customer;
import com.khaugully.domain.DeliveryPartner;
import com.khaugully.domain.EntityId;
import com.khaugully.domain.EntityId.CustomerId;
import com.khaugully.domain.EntityId.OrderId;
import com.khaugully.domain.EntityId.RestaurantId;
import com.khaugully.domain.Location;
import com.khaugully.domain.MenuItem;
import com.khaugully.domain.Money;
import com.khaugully.domain.Order;
import com.khaugully.domain.OrderStatus;
import com.khaugully.domain.Rating;
import com.khaugully.domain.Restaurant;
import com.khaugully.failure.InvalidInputException;
import com.khaugully.failure.NotFoundException;
import com.khaugully.persistence.PlatformData;
import com.khaugully.pricing.PricingStrategy;
import com.khaugully.simulation.ProgressPort;
import java.time.Clock;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * FACADE: the console (or a future GUI) talks to this one class. All collaborators are injected
 * through the constructor (composition root = Main), including the Clock, so tests control time.
 */
public final class OrderService implements ProgressPort {
    private final PlatformData data;
    private final Dispatcher dispatch;
    private final PricingStrategy pricing;
    private final Clock clock;
    private final List<OrderListener> listeners = new CopyOnWriteArrayList<>();   // read often, changed rarely

    public OrderService(PlatformData data, Dispatcher dispatcher, PricingStrategy pricing, Clock clock) {
        this.data = Objects.requireNonNull(data);
        this.pricing = Objects.requireNonNull(pricing);
        this.clock = Objects.requireNonNull(clock);
        this.dispatch = Objects.requireNonNull(dispatcher);
        // After a restart, orders that never got a partner go back into the waiting queue, oldest first.
        data.orders().values().stream()
                .filter(o -> !o.status().isTerminal() && o.partner().isEmpty())
                .sorted(Comparator.comparing(o -> o.timeline().get(0).at()))
                .forEach(dispatch::submit);
    }

    public void addListener(OrderListener l) { listeners.add(Objects.requireNonNull(l)); }

    // ------------------------------------------------------------ registration
    public Restaurant registerRestaurant(String name, Location where) {
        Restaurant r = new Restaurant(data.nextRestaurantId(), name, where);
        data.restaurants().put(r.id(), r);
        return r;
    }

    public void addMenuItem(RestaurantId id, String name, Money price) {
        find(data.restaurants(), id, "Restaurant").addMenuItem(new MenuItem(name, price));
    }

    public Customer registerCustomer(String name, Location where) {
        Customer c = new Customer(data.nextCustomerId(), name, where);
        data.customers().put(c.id(), c);
        return c;
    }

    public DeliveryPartner registerPartner(String name, Location where) {
        DeliveryPartner p = new DeliveryPartner(data.nextPartnerId(), name, where);
        data.partners().put(p.id(), p);
        announce(dispatch.drain());                 // a new partner may unblock waiting orders
        return p;
    }

    // ------------------------------------------------------------ orders
    /** @param request item name to quantity */
    public Order placeOrder(CustomerId customerId, RestaurantId restaurantId, Map<String, Integer> request) {
        Customer customer = find(data.customers(), customerId, "Customer");
        Restaurant restaurant = find(data.restaurants(), restaurantId, "Restaurant");
        if (request == null || request.isEmpty()) throw new InvalidInputException("Select at least one item");

        Map<MenuItem, Integer> merged = new LinkedHashMap<>();
        request.forEach((name, qty) -> {
            if (qty == null || qty <= 0) throw new InvalidInputException("Quantity must be positive for " + name);
            MenuItem item = restaurant.findItem(name).orElseThrow(() ->
                    new InvalidInputException("'%s' is not on the menu of %s".formatted(name, restaurant.name())));
            merged.merge(item, qty, Integer::sum);
        });
        List<Order.Line> lines = merged.entrySet().stream().map(e -> new Order.Line(e.getKey(), e.getValue())).toList();

        double km = restaurant.location().distanceTo(customer.location());
        Money fee = pricing.deliveryFee(km, LocalTime.now(clock));
        Order order = Order.place(data.nextOrderId(), customer, restaurant, lines, fee, clock.instant());
        data.orders().put(order.id(), order);
        fire(order, "order placed, delivery fee " + fee);

        announce(dispatch.submit(order));
        return order;
    }

    @Override public OrderStatus advance(OrderId id) {
        Order o = order(id);
        OrderStatus next = o.advance(clock.instant());      // atomic inside Order
        afterTransition(o, next);
        return next;
    }

    public void cancel(OrderId id) {
        Order o = order(id);
        o.transitionTo(OrderStatus.CANCELLED, clock.instant());
        afterTransition(o, OrderStatus.CANCELLED);
    }

    private void afterTransition(Order o, OrderStatus next) {
        fire(o, "status -> " + next);
        if (next.isTerminal()) {
            // Only the thread whose transition succeeded gets here, so the partner is released exactly once.
            o.partner().ifPresent(p -> p.release(next == OrderStatus.DELIVERED ? o.customer().location() : p.location()));
            announce(dispatch.drain());                     // a freed partner may serve a waiting order
        }
    }

    public void rate(OrderId id, int restaurantStars, int partnerStars) {
        Order o = order(id);
        Rating forRestaurant = new Rating(restaurantStars);     // validate BOTH before changing anything
        Rating forPartner = new Rating(partnerStars);
        o.markRated();
        o.restaurant().rate(forRestaurant);
        o.partner().ifPresent(p -> p.rate(forPartner));
        fire(o, "rated");
    }

    // ------------------------------------------------------------ queries
    @Override public OrderStatus statusOf(OrderId id) { return order(id).status(); }
    public Order order(OrderId id)                    { return find(data.orders(), id, "Order"); }
    public int waitingOrders()                        { return dispatch.waitingCount(); }

    public List<Order> orders()                { return sorted(data.orders().values(), o -> o.id().value()); }
    public List<DeliveryPartner> partners()    { return sorted(data.partners().values(), p -> p.id().value()); }
    public List<Restaurant> restaurants()      { return sorted(data.restaurants().values(), r -> r.id().value()); }
    public List<Customer> customers()          { return sorted(data.customers().values(), c -> c.id().value()); }

    // ------------------------------------------------------------ helpers
    private static <T> List<T> sorted(java.util.Collection<T> c, java.util.function.Function<T, String> key) {
        return c.stream().sorted(Comparator.comparing(key)).toList();
    }

    private static <I extends EntityId, T> T find(Map<I, T> map, I id, String kind) {
        T v = map.get(id);
        if (v == null) throw new NotFoundException(kind, id.value());
        return v;
    }

    private void announce(List<Dispatcher.Assignment> made) {
        made.forEach(a -> fire(a.order(), "partner assigned: %s (%s)".formatted(a.partner().name(), a.partner().id())));
    }

    /** Observer done safely: one bad listener cannot break the others or the order flow. */
    private void fire(Order o, String message) {
        OrderEvent e = new OrderEvent(o.id(), message, clock.instant());
        for (OrderListener l : listeners) {
            try { l.onEvent(e); }
            catch (RuntimeException ex) { System.err.println("[listener failed] " + ex); }
        }
    }
}
