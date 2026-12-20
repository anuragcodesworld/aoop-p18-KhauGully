package com.khaugully.domain;

import static com.khaugully.testkit.TestKit.*;

import com.khaugully.domain.EntityId.*;
import com.khaugully.failure.*;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Lead's tests: invariants of the model, written as sentences first. */
public class DomainTests {
    static final Instant T0 = Instant.parse("2026-12-08T10:00:00Z");

    static Order sampleOrder(boolean withPartner) {
        Restaurant r = new Restaurant(RestaurantId.of(1), "Spice Hub", new Location(0, 0));
        r.addMenuItem(new MenuItem("Biryani", Money.rupees(220)));
        Customer c = new Customer(CustomerId.of(1), "Asha", new Location(3, 4));
        Order o = Order.place(OrderId.of(1), c, r, List.of(new Order.Line(r.menu().get(0), 2)), Money.rupees(30), T0);
        if (withPartner) o.assignPartner(new DeliveryPartner(PartnerId.of(1), "Kiran", new Location(1, 1)));
        return o;
    }

    public static void main(String[] args) {
        section("Money");
        test("0.10 + 0.20 is exactly 0.30 (a double could not promise this)", () ->
                equal(Money.parse("0.30"), Money.parse("0.10").plus(Money.parse("0.20")), "sum"));
        test("allocate never loses or invents a paisa", () -> {
            List<Money> shares = Money.inr(100).allocate(3);
            equal(100L, shares.stream().mapToLong(Money::paise).sum(), "sum of shares");
            equal(34L, shares.get(0).paise(), "first share gets the remainder");
        });
        test("money can never be negative", () -> {
            assertThrows(InvalidInputException.class, () -> Money.inr(-1), "negative constructor");
            assertThrows(InvalidInputException.class, () -> Money.rupees(1).minus(Money.rupees(2)), "overdraw");
        });
        test("three decimals are rejected, not rounded", () ->
                assertThrows(InvalidInputException.class, () -> Money.parse("10.005"), "parse"));
        test("scale rounds half-up", () -> equal(Money.inr(15), Money.inr(10).scale(150), "10p x 150%"));

        section("Typed ids");
        test("an id of the wrong kind is rejected", () ->
                assertThrows(InvalidInputException.class, () -> new OrderId("R1"), "R1 as OrderId"));
        test("ids are normalised and value-equal (safe map keys)", () ->
                equal(new OrderId("O7"), new OrderId("  o7 "), "normalised equality"));

        section("Value objects");
        test("rating outside 1..5 cannot exist", () ->
                assertThrows(InvalidInputException.class, () -> new Rating(6), "rating 6"));
        test("menu item needs a name and a positive price", () -> {
            assertThrows(InvalidInputException.class, () -> new MenuItem(" ", Money.rupees(1)), "blank name");
            assertThrows(InvalidInputException.class, () -> new MenuItem("Tea", Money.ZERO), "zero price");
        });
        test("distance is Euclidean", () -> equal(5.0, new Location(0, 0).distanceTo(new Location(3, 4)), "3-4-5"));

        section("OrderStatus state machine");
        test("terminal states have no exits", () -> {
            check(OrderStatus.DELIVERED.isTerminal() && OrderStatus.CANCELLED.isTerminal(), "terminal");
            check(!OrderStatus.PLACED.isTerminal(), "PLACED is not terminal");
        });
        test("cannot cancel once preparing or later", () -> {
            check(!OrderStatus.PREPARING.canMoveTo(OrderStatus.CANCELLED), "PREPARING->CANCELLED");
            check(!OrderStatus.PICKED_UP.canMoveTo(OrderStatus.CANCELLED), "PICKED_UP->CANCELLED");
        });
        test("every non-terminal status has a happy-path step that is allowed", () -> {
            for (OrderStatus s : OrderStatus.values())
                s.happyPathNext().ifPresent(n -> check(s.canMoveTo(n), s + "->" + n));
        });

        section("Restaurant and Order");
        test("duplicate menu item (case-insensitive) is rejected", () -> {
            Restaurant r = new Restaurant(RestaurantId.of(1), "X", new Location(0, 0));
            r.addMenuItem(new MenuItem("Naan", Money.rupees(40)));
            assertThrows(InvalidInputException.class, () -> r.addMenuItem(new MenuItem("NAAN", Money.rupees(50))), "dup");
        });
        test("order total = lines + delivery fee", () -> equal(Money.rupees(470), sampleOrder(false).total(), "total"));
        test("order must have at least one line", () -> assertThrows(InvalidInputException.class, () ->
                Order.place(OrderId.of(2), new Customer(CustomerId.of(1), "A", new Location(0, 0)),
                        new Restaurant(RestaurantId.of(1), "R", new Location(0, 0)), List.of(), Money.ZERO, T0), "no lines"));
        test("illegal jump PLACED -> DELIVERED is refused", () ->
                assertThrows(IllegalTransitionException.class, () -> sampleOrder(true).transitionTo(OrderStatus.DELIVERED, T0), "jump"));
        test("PICKED_UP without a partner is refused", () -> {
            Order o = sampleOrder(false);
            o.advance(T0); o.advance(T0);          // CONFIRMED, PREPARING
            assertThrows(IllegalTransitionException.class, () -> o.advance(T0), "pickup without partner");
        });
        test("full happy path records a timeline ending in the status", () -> {
            Order o = sampleOrder(true);
            while (!o.status().isTerminal()) o.advance(T0);
            equal(OrderStatus.DELIVERED, o.status(), "status");
            equal(5, o.timeline().size(), "timeline entries");
        });
        test("rating only after delivery, and only once", () -> {
            Order o = sampleOrder(true);
            assertThrows(InvalidInputException.class, o::markRated, "rate before delivery");
            while (!o.status().isTerminal()) o.advance(T0);
            o.markRated();
            assertThrows(InvalidInputException.class, o::markRated, "rate twice");
        });
        test("timeline is a defensive copy", () -> {
            Order o = sampleOrder(false);
            assertThrows(UnsupportedOperationException.class, () -> o.timeline().clear(), "escape via timeline");
        });

        section("DeliveryPartner concurrency");
        test("100 racing threads: exactly one wins tryReserve", () -> {
            DeliveryPartner p = new DeliveryPartner(PartnerId.of(1), "Kiran", new Location(0, 0));
            ExecutorService pool = Executors.newFixedThreadPool(16);
            AtomicInteger winners = new AtomicInteger();
            CountDownLatch go = new CountDownLatch(1);
            List<Future<?>> fs = new java.util.ArrayList<>();
            for (int i = 0; i < 100; i++) fs.add(pool.submit(() -> {
                try { go.await(); } catch (InterruptedException e) { return; }
                if (p.tryReserve()) winners.incrementAndGet();
            }));
            go.countDown();
            for (Future<?> f : fs) { try { f.get(); } catch (Exception e) { throw new AssertionError(e); } }
            pool.shutdown();
            equal(1, winners.get(), "winners");
            check(!p.isAvailable(), "partner is busy afterwards");
        });
        test("release frees the partner at the new location", () -> {
            DeliveryPartner p = new DeliveryPartner(PartnerId.of(1), "Kiran", new Location(0, 0));
            p.tryReserve();
            p.release(new Location(5, 5));
            check(p.isAvailable(), "available again");
            equal(new Location(5, 5), p.location(), "moved");
        });

        finish();
    }
}
