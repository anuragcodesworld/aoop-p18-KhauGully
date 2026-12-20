package com.khaugully.app;

import com.khaugully.domain.Customer;
import com.khaugully.domain.EntityId.CustomerId;
import com.khaugully.domain.EntityId.OrderId;
import com.khaugully.domain.EntityId.RestaurantId;
import com.khaugully.domain.Location;
import com.khaugully.domain.Money;
import com.khaugully.domain.Order;
import com.khaugully.domain.Restaurant;
import com.khaugully.failure.FoodDeliveryException;
import com.khaugully.failure.InvalidInputException;
import com.khaugully.service.OrderService;
import com.khaugully.simulation.ProgressSimulator;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.OptionalDouble;
import java.util.Scanner;

/** Menu-driven console. Knows only OrderService and the ProgressSimulator interface - never a concrete engine. */
public final class ConsoleApp {
    private record Command(String label, Runnable action) {}

    private final OrderService service;
    private final ProgressSimulator simulator;
    private final Runnable save;                       // how to persist; injected, so the UI knows nothing about files
    private final Scanner in = new Scanner(System.in);
    private final Map<String, Command> commands = new LinkedHashMap<>();   // keeps menu order

    public ConsoleApp(OrderService service, ProgressSimulator simulator, Runnable save) {
        this.service = service;
        this.simulator = simulator;
        this.save = save;
        service.addListener(e -> System.out.printf("   [event] %s: %s%n", e.orderId(), e.message()));
        registerCommands();
    }

    private void registerCommands() {
        commands.put("1", new Command("Register restaurant", () ->
                System.out.println("   Created " + service.registerRestaurant(ask("Name"), askLocation()))));
        commands.put("2", new Command("Add menu item", () ->
                service.addMenuItem(new RestaurantId(ask("Restaurant id")), ask("Item name"), Money.parse(ask("Price (e.g. 220.50)")))));
        commands.put("3", new Command("Register customer", () ->
                System.out.println("   Created " + service.registerCustomer(ask("Name"), askLocation()))));
        commands.put("4", new Command("Register delivery partner", () ->
                System.out.println("   Created " + service.registerPartner(ask("Name"), askLocation()))));
        commands.put("5", new Command("Place order", this::placeOrder));
        commands.put("6", new Command("Advance order status", () -> service.advance(new OrderId(ask("Order id")))));
        commands.put("7", new Command("Cancel order", () -> service.cancel(new OrderId(ask("Order id")))));
        commands.put("8", new Command("Rate order", () -> service.rate(new OrderId(ask("Order id")),
                askInt("Restaurant rating 1-5"), askInt("Partner rating 1-5"))));
        commands.put("9", new Command("Simulate an order with threads", () ->
                simulator.start(new OrderId(ask("Order id")), Duration.ofSeconds(2))));
        commands.put("10", new Command("Show orders and timelines", this::showOrders));
        commands.put("11", new Command("Show partners", this::showPartners));
        commands.put("12", new Command("Show restaurants and menus", this::showRestaurants));
        commands.put("13", new Command("DEMO: 3 orders, nearest partners, one delivered", this::demo));
    }

    public void run() {
        try {
            while (true) {
                System.out.println("\n=== KhauGully Order Management ===");
                commands.forEach((k, c) -> System.out.printf("%2s. %s%n", k, c.label()));
                System.out.println(" 0. Save and exit");
                System.out.print("Choice: ");
                String choice = in.nextLine().trim();
                if (choice.equals("0")) break;
                Command cmd = commands.get(choice);
                if (cmd == null) { System.out.println("   Unknown option."); continue; }
                try {
                    cmd.action().run();
                    save.run();
                } catch (FoodDeliveryException e) {
                    System.out.println("   Error: " + e.getMessage());     // invalid input never crashes the program
                }
            }
        } catch (NoSuchElementException endOfInput) {
            System.out.println();                                          // Ctrl+D / closed stdin: leave cleanly
        } finally {
            save.run();
            simulator.close();
        }
    }

    // ------------------------------------------------------------ actions
    private void placeOrder() {
        CustomerId customer = new CustomerId(ask("Customer id"));
        RestaurantId restaurant = new RestaurantId(ask("Restaurant id"));
        Map<String, Integer> request = new LinkedHashMap<>();
        for (String part : ask("Items (e.g. Biryani:2,Naan:1)").split(",")) {
            int colon = part.lastIndexOf(':');
            if (colon < 0) throw new InvalidInputException("Use the format Name:Quantity");
            try {
                request.merge(part.substring(0, colon).trim(), Integer.parseInt(part.substring(colon + 1).trim()), Integer::sum);
            } catch (NumberFormatException e) {
                throw new InvalidInputException("Quantity must be a whole number: " + part.substring(colon + 1));
            }
        }
        Order o = service.placeOrder(customer, restaurant, request);
        System.out.printf("   Order %s placed. Subtotal %s + delivery %s = %s%n",
                o.id(), o.subtotal(), o.deliveryFee(), o.total());
    }

    private void showOrders() {
        service.orders().forEach(o -> {
            System.out.printf("%s | %s -> %s | %s | partner: %s | total %s%n", o.id(), o.restaurant().name(),
                    o.customer().name(), o.status(), o.partner().map(p -> p.name()).orElse("waiting"), o.total());
            o.timeline().forEach(s -> System.out.printf("      %s  %s%n", s.at().toString().substring(11, 19), s.status()));
        });
        System.out.println("   Orders waiting for a partner: " + service.waitingOrders());
    }

    private void showPartners() {
        service.partners().forEach(p -> System.out.printf("%s | %s | at (%.1f, %.1f) | rating %s%n",
                p, p.availability(), p.location().x(), p.location().y(), fmt(p.averageRating())));
    }

    private void showRestaurants() {
        service.restaurants().forEach(r -> {
            System.out.println(r + " at (" + r.location().x() + ", " + r.location().y() + ") rating " + fmt(r.averageRating()));
            r.menu().forEach(m -> System.out.printf("      %-14s %s%n", m.name(), m.price()));
        });
    }

    /** The mandatory demo scenario: three orders, partners by distance, one order taken to delivered. */
    private void demo() {
        Restaurant spice = service.registerRestaurant("Spice Hub", new Location(2, 3));
        Restaurant pizza = service.registerRestaurant("Pizza Corner", new Location(8, 1));
        service.addMenuItem(spice.id(), "Biryani", Money.parse("220"));
        service.addMenuItem(spice.id(), "Naan", Money.parse("40"));
        service.addMenuItem(pizza.id(), "Margherita", Money.parse("300"));
        Customer asha = service.registerCustomer("Asha", new Location(5, 5));
        Customer ravi = service.registerCustomer("Ravi", new Location(9, 2));
        Customer meena = service.registerCustomer("Meena", new Location(1, 1));
        service.registerPartner("Kiran", new Location(1, 4));
        service.registerPartner("Syed", new Location(7, 2));

        System.out.println("\n-- Placing 3 orders with only 2 partners --");
        Order first = service.placeOrder(asha.id(), spice.id(), Map.of("Biryani", 2));
        service.placeOrder(ravi.id(), pizza.id(), Map.of("Margherita", 1));
        service.placeOrder(meena.id(), spice.id(), Map.of("Naan", 3));
        System.out.println("\n-- Orders and partners now --");
        showOrders();
        showPartners();

        System.out.println("\n-- Taking " + first.id() + " to DELIVERED (frees its partner for the waiting order) --");
        while (!service.statusOf(first.id()).isTerminal()) service.advance(first.id());
        showOrders();
        showPartners();
    }

    // ------------------------------------------------------------ input helpers
    private String ask(String prompt) { System.out.print("   " + prompt + ": "); return in.nextLine(); }

    private double askDouble(String prompt) {
        String s = ask(prompt);
        try { return Double.parseDouble(s.trim()); }
        catch (NumberFormatException e) { throw new InvalidInputException("Not a number: " + s); }
    }

    private int askInt(String prompt) {
        String s = ask(prompt);
        try { return Integer.parseInt(s.trim()); }
        catch (NumberFormatException e) { throw new InvalidInputException("Not a whole number: " + s); }
    }

    private Location askLocation() { return new Location(askDouble("x coordinate (km)"), askDouble("y coordinate (km)")); }

    private static String fmt(OptionalDouble d) { return d.isPresent() ? "%.1f".formatted(d.getAsDouble()) : "n/a"; }
}
