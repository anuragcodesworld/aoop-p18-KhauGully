package com.khaugully.service;

import static com.khaugully.testkit.TestKit.*;

import com.khaugully.app.ConsoleApp;
import com.khaugully.domain.*;
import com.khaugully.domain.EntityId.*;
import com.khaugully.failure.*;
import com.khaugully.persistence.*;
import com.khaugully.pricing.PricingStrategy;
import com.khaugully.simulation.ProgressSimulator;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Anup's tests: OrderService, persistence and ConsoleApp, using TEST DOUBLES for Jaivardhan's parts
 * (FakeDispatcher, a lambda PricingStrategy, a no-op simulator). So this suite passes on Anup's branch alone.
 */
public class ServiceTests {
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC);
    /** fee in paise = distance in km x 100, so tests can predict it exactly */
    static final PricingStrategy PRICING = (km, t) -> Money.inr(Math.round(km * 100));

    static OrderService service(PlatformData d) {
        return new OrderService(d, new FakeDispatcher(() -> d.partners().values()), PRICING, CLOCK);
    }

    /** Spice Hub (2,3), Pizza Corner (8,1); customers Asha, Ravi, Meena; partners Kiran (P1), Syed (P2). */
    record World(OrderService s, Restaurant spice, Restaurant pizza, Customer asha, Customer ravi, Customer meena,
                 DeliveryPartner kiran, DeliveryPartner syed) {
        static World build(PlatformData data) {
            OrderService s = service(data);
            Restaurant spice = s.registerRestaurant("Spice Hub", new Location(2, 3));
            Restaurant pizza = s.registerRestaurant("Pizza Corner", new Location(8, 1));
            s.addMenuItem(spice.id(), "Biryani", Money.parse("220"));
            s.addMenuItem(spice.id(), "Naan", Money.parse("40"));
            s.addMenuItem(pizza.id(), "Margherita", Money.parse("300"));
            return new World(s, spice, pizza,
                    s.registerCustomer("Asha", new Location(5, 5)), s.registerCustomer("Ravi", new Location(9, 2)),
                    s.registerCustomer("Meena", new Location(1, 1)),
                    s.registerPartner("Kiran", new Location(1, 4)), s.registerPartner("Syed", new Location(7, 2)));
        }
    }

    static void deliver(OrderService s, OrderId id) { while (!s.statusOf(id).isTerminal()) s.advance(id); }

    public static void main(String[] args) throws Exception {
        section("OrderService (facade)");
        test("3 orders, 2 partners: third waits; delivering one frees a partner for it", () -> {
            World w = World.build(new PlatformData());
            Order o1 = w.s.placeOrder(w.asha.id(), w.spice.id(), Map.of("Biryani", 2));
            Order o2 = w.s.placeOrder(w.ravi.id(), w.pizza.id(), Map.of("Margherita", 1));
            Order o3 = w.s.placeOrder(w.meena.id(), w.spice.id(), Map.of("Naan", 3));
            check(o1.partner().isPresent() && o2.partner().isPresent(), "first two assigned");
            check(o3.partner().isEmpty(), "third is waiting");
            equal(1, w.s.waitingOrders(), "waiting");
            deliver(w.s, o1.id());
            check(o3.partner().isPresent(), "freed partner picked up the waiting order");
            equal(new Location(5, 5), o1.partner().orElseThrow().location(), "partner stands at the customer's door");
        });
        test("delivery fee comes from the injected pricing strategy and the real distance", () -> {
            World w = World.build(new PlatformData());
            Order o = w.s.placeOrder(w.asha.id(), w.spice.id(), Map.of("Biryani", 1));   // (2,3)->(5,5) = 3.6056 km
            equal(Money.inr(361), o.deliveryFee(), "fee");
            equal(Money.inr(22000 + 361), o.total(), "total");
        });
        test("cancel frees the partner and serves the queue", () -> {
            World w = World.build(new PlatformData());
            Order o1 = w.s.placeOrder(w.asha.id(), w.spice.id(), Map.of("Naan", 1));
            w.s.placeOrder(w.ravi.id(), w.pizza.id(), Map.of("Margherita", 1));
            Order o3 = w.s.placeOrder(w.meena.id(), w.spice.id(), Map.of("Naan", 1));
            w.s.cancel(o1.id());
            check(o3.partner().isPresent(), "waiting order served after cancel");
        });
        test("ratings reach restaurant and partner; a second rating is refused", () -> {
            World w = World.build(new PlatformData());
            Order o = w.s.placeOrder(w.asha.id(), w.spice.id(), Map.of("Naan", 1));
            deliver(w.s, o.id());
            w.s.rate(o.id(), 5, 4);
            equal(5.0, w.spice.averageRating().getAsDouble(), "restaurant rating");
            equal(4.0, o.partner().orElseThrow().averageRating().getAsDouble(), "partner rating");
            assertThrows(InvalidInputException.class, () -> w.s.rate(o.id(), 1, 1), "double rating");
        });
        test("a throwing listener cannot break the order flow", () -> {
            World w = World.build(new PlatformData());
            AtomicInteger good = new AtomicInteger();
            w.s.addListener(e -> { throw new IllegalStateException("boom"); });
            w.s.addListener(e -> good.incrementAndGet());
            w.s.placeOrder(w.asha.id(), w.spice.id(), Map.of("Naan", 1));
            check(good.get() >= 1, "the healthy listener still received events");
        });

        section("Error cases (invalid input never crashes)");
        World w = World.build(new PlatformData());
        test("unknown restaurant", () -> assertThrows(NotFoundException.class,
                () -> w.s.placeOrder(w.asha.id(), RestaurantId.of(99), Map.of("Naan", 1)), "unknown restaurant"));
        test("item not on the menu", () -> assertThrows(InvalidInputException.class,
                () -> w.s.placeOrder(w.asha.id(), w.spice.id(), Map.of("Sushi", 1)), "bad item"));
        test("zero quantity", () -> assertThrows(InvalidInputException.class,
                () -> w.s.placeOrder(w.asha.id(), w.spice.id(), Map.of("Naan", 0)), "qty 0"));
        test("empty order", () -> assertThrows(InvalidInputException.class,
                () -> w.s.placeOrder(w.asha.id(), w.spice.id(), Map.of()), "empty"));
        test("rating out of range changes nothing", () -> {
            Order o = w.s.placeOrder(w.asha.id(), w.spice.id(), Map.of("Naan", 1));
            deliver(w.s, o.id());
            assertThrows(InvalidInputException.class, () -> w.s.rate(o.id(), 9, 3), "rating 9");
            check(!o.isRated(), "order must not be marked rated after a failed rating");
        });
        test("cancelling or advancing a delivered order", () -> {
            Order o = w.s.placeOrder(w.ravi.id(), w.pizza.id(), Map.of("Margherita", 1));
            deliver(w.s, o.id());
            assertThrows(IllegalTransitionException.class, () -> w.s.cancel(o.id()), "cancel delivered");
            assertThrows(IllegalTransitionException.class, () -> w.s.advance(o.id()), "advance delivered");
        });

        section("Persistence (file format v1)");
        Path dir = Files.createTempDirectory("khaugully");
        test("round trip: everything survives save + load", () -> {
            Path file = dir.resolve("a.txt");
            PlatformData data = new PlatformData();
            World x = World.build(data);
            x.s.addMenuItem(x.spice.id(), "Mix | Grill & Co, 100%", Money.parse("99.50"));   // awkward characters
            Order o1 = x.s.placeOrder(x.asha.id(), x.spice.id(), Map.of("Biryani", 2, "Mix | Grill & Co, 100%", 1));
            x.s.placeOrder(x.ravi.id(), x.pizza.id(), Map.of("Margherita", 1));
            Order o3 = x.s.placeOrder(x.meena.id(), x.spice.id(), Map.of("Naan", 3));        // waiting
            deliver(x.s, o1.id());                                                           // o3 gets a partner
            x.s.rate(o1.id(), 5, 3);
            new FileDataStore(file).save(data);

            PlatformData back = new FileDataStore(file).load();
            OrderService s2 = service(back);
            equal(3, s2.orders().size(), "orders");
            equal(2, s2.partners().size(), "partners");
            Order r1 = s2.order(o1.id());
            equal(OrderStatus.DELIVERED, r1.status(), "status");
            equal(o1.total(), r1.total(), "total");
            equal(o1.timeline().size(), r1.timeline().size(), "timeline");
            check(r1.isRated(), "rated flag");
            equal(5.0, s2.restaurants().get(0).averageRating().getAsDouble(), "restaurant rating");
            equal("Mix | Grill & Co, 100%", s2.restaurants().get(0).menu().get(2).name(), "special characters");
            equal(o3.partner().orElseThrow().id(), s2.order(o3.id()).partner().orElseThrow().id(), "o3 partner");
            equal(OrderId.of(4), back.nextOrderId(), "id counters continue, no id reuse");
        });
        test("unfinished unassigned orders are re-queued after restart", () -> {
            Path file = dir.resolve("b.txt");
            PlatformData data = new PlatformData();
            World x = World.build(data);
            Order first = x.s.placeOrder(x.asha.id(), x.spice.id(), Map.of("Naan", 1));
            x.s.placeOrder(x.ravi.id(), x.pizza.id(), Map.of("Margherita", 1));
            Order waiting = x.s.placeOrder(x.meena.id(), x.spice.id(), Map.of("Naan", 1));
            new FileDataStore(file).save(data);
            OrderService s2 = service(new FileDataStore(file).load());
            equal(1, s2.waitingOrders(), "queue rebuilt");
            deliver(s2, first.id());
            check(s2.order(waiting.id()).partner().isPresent(), "waiting order served after restart");
        });
        test("missing file starts empty", () ->
                equal(0, new FileDataStore(dir.resolve("none.txt")).load().orders().size(), "orders"));
        test("corrupt file gives StorageException naming the line", () -> {
            Path file = dir.resolve("bad.txt");
            Files.writeString(file, "FORMAT|1\nR|R1|Spice|not-a-number|3\n");
            try { new FileDataStore(file).load(); throw new AssertionError("no exception"); }
            catch (StorageException e) { check(e.getMessage().contains("line 2"), "message should name line 2: " + e.getMessage()); }
        });
        test("future format version is refused, not misread", () -> {
            Path file = dir.resolve("v9.txt");
            Files.writeString(file, "FORMAT|9\n");
            assertThrows(StorageException.class, () -> new FileDataStore(file).load(), "version 9");
        });
        test("dangling reference is refused", () -> {
            Path file = dir.resolve("dangling.txt");
            Files.writeString(file, "FORMAT|1\nO|O1|C1|R1|2000|PLACED|-|false|Tea*1*1000|PLACED@0\n");
            assertThrows(StorageException.class, () -> new FileDataStore(file).load(), "dangling");
        });

        section("ConsoleApp (scripted keyboard input)");
        ProgressSimulator noSim = new ProgressSimulator() {
            public void start(OrderId id, Duration step) {}
            public void close() {}
        };
        test("bad input prints an error and the menu keeps running", () -> {
            String out = runConsole("abc\n5\nC1\nR1\nSushi:1\n5\nC1\nR1\nNaan:x\n6\nO99\n6\nbanana\n8\nO1\n9\n0\n", World.build(new PlatformData()).s, noSim, new AtomicInteger());
            check(out.contains("Unknown option"), "unknown menu option");
            check(out.contains("is not on the menu"), "item not on menu");
            check(out.contains("Quantity must be a whole number"), "bad quantity");
            check(out.contains("was not found"), "unknown order");
            check(out.contains("is not a valid order id"), "malformed id");
        });
        test("demo option 13 runs and reaches DELIVERED; data is saved after commands", () -> {
            AtomicInteger saves = new AtomicInteger();
            String out = runConsole("13\n0\n", service(new PlatformData()), noSim, saves);
            check(out.contains("DELIVERED"), "demo shows a delivered order");
            check(out.contains("waiting"), "demo shows a waiting order");
            check(saves.get() >= 2, "saved after the command and on exit");
        });
        test("closed input ends the program cleanly", () -> {
            AtomicInteger saves = new AtomicInteger();
            runConsole("", service(new PlatformData()), noSim, saves);      // EOF immediately
            check(saves.get() >= 1, "saved on the way out");
        });

        finish();
    }

    /** Feeds scripted keystrokes to ConsoleApp and returns everything it printed. */
    static String runConsole(String keys, OrderService s, ProgressSimulator sim, AtomicInteger saves) {
        InputStream oldIn = System.in;
        PrintStream oldOut = System.out;
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        try {
            System.setIn(new ByteArrayInputStream(keys.getBytes(StandardCharsets.UTF_8)));
            System.setOut(new PrintStream(buf, true, StandardCharsets.UTF_8));
            new ConsoleApp(s, sim, saves::incrementAndGet).run();
        } finally {
            System.setIn(oldIn);
            System.setOut(oldOut);
        }
        return buf.toString(StandardCharsets.UTF_8);
    }
}
