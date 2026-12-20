package com.khaugully.persistence;

import com.khaugully.domain.Customer;
import com.khaugully.domain.DeliveryPartner;
import com.khaugully.domain.EntityId.CustomerId;
import com.khaugully.domain.EntityId.OrderId;
import com.khaugully.domain.EntityId.PartnerId;
import com.khaugully.domain.EntityId.RestaurantId;
import com.khaugully.domain.Location;
import com.khaugully.domain.MenuItem;
import com.khaugully.domain.Money;
import com.khaugully.domain.Order;
import com.khaugully.domain.OrderStatus;
import com.khaugully.domain.Rating;
import com.khaugully.domain.Restaurant;
import com.khaugully.failure.StorageException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The SERIALIZED FORM is a published contract, not an accident of Java serialization.
 * Plain text, one record per line, '|' between fields, free text URL-encoded.
 * Version 1 layout (record order matters: parents are written before children):
 * <pre>
 * FORMAT|1
 * SEQ|O|3                         id counter per prefix
 * R|id|name|x|y                   restaurant            M|restaurantId|name|paise   menu item
 * RR|restaurantId|5,4             ratings
 * C|id|name|x|y                   customer
 * P|id|name|x|y|AVAILABLE|BUSY    partner               PR|partnerId|5,3            ratings
 * O|id|customerId|restaurantId|feePaise|STATUS|partnerId or -|rated|name*qty*paise;...|STATUS@epochMilli;...
 * </pre>
 * Schema evolution rule: a new version bumps FORMAT and the decoder must keep reading older versions.
 */
final class PlatformCodec {
    static final int VERSION = 1;
    private PlatformCodec() {}

    static List<String> encode(PlatformData d) {
        List<String> out = new ArrayList<>();
        out.add("FORMAT|" + VERSION);
        d.counterSnapshot().forEach((p, v) -> out.add("SEQ|" + p + "|" + v));

        d.restaurants().values().stream().sorted(Comparator.comparing((Restaurant r) -> r.id().value())).forEach(r -> {
            out.add(String.join("|", "R", r.id().value(), enc(r.name()),
                    String.valueOf(r.location().x()), String.valueOf(r.location().y())));
            r.menu().forEach(m -> out.add(String.join("|", "M", r.id().value(), enc(m.name()), String.valueOf(m.price().paise()))));
            out.add("RR|" + r.id().value() + "|" + stars(r.ratings().stars()));
        });
        d.customers().values().stream().sorted(Comparator.comparing((Customer c) -> c.id().value())).forEach(c ->
            out.add(String.join("|", "C", c.id().value(), enc(c.name()),
                    String.valueOf(c.location().x()), String.valueOf(c.location().y()))));
        d.partners().values().stream().sorted(Comparator.comparing((DeliveryPartner p) -> p.id().value())).forEach(p -> {
            Location l = p.location();
            out.add(String.join("|", "P", p.id().value(), enc(p.name()),
                    String.valueOf(l.x()), String.valueOf(l.y()), p.availability().name()));
            out.add("PR|" + p.id().value() + "|" + stars(p.ratings().stars()));
        });
        d.orders().values().stream().sorted(Comparator.comparing((Order o) -> o.id().value())).forEach(o -> {
            String lines = o.lines().stream()
                    .map(l -> enc(l.item().name()) + "*" + l.quantity() + "*" + l.item().price().paise())
                    .collect(Collectors.joining(";"));
            String timeline = o.timeline().stream()
                    .map(s -> s.status() + "@" + s.at().toEpochMilli())
                    .collect(Collectors.joining(";"));
            out.add(String.join("|", "O", o.id().value(), o.customer().id().value(), o.restaurant().id().value(),
                    String.valueOf(o.deliveryFee().paise()), o.status().name(),
                    o.partner().map(p -> p.id().value()).orElse("-"), String.valueOf(o.isRated()), lines, timeline));
        });
        return out;
    }

    static PlatformData decode(List<String> lines) {
        PlatformData d = new PlatformData();
        int n = 0;
        String current = "";
        try {
            for (String line : lines) {
                n++;
                current = line;
                if (line.isBlank()) continue;
                String[] f = line.split("\\|", -1);
                switch (f[0]) {
                    case "FORMAT" -> {
                        if (Integer.parseInt(f[1]) != VERSION)
                            throw new StorageException("Unsupported data format version " + f[1], null);
                    }
                    case "SEQ" -> d.restoreCounter(f[1].charAt(0), Long.parseLong(f[2]));
                    case "R" -> {
                        Restaurant r = new Restaurant(new RestaurantId(f[1]), dec(f[2]), loc(f[3], f[4]));
                        d.restaurants().put(r.id(), r);
                    }
                    case "M" -> d.restaurants().get(new RestaurantId(f[1]))
                            .addMenuItem(new MenuItem(dec(f[2]), Money.inr(Long.parseLong(f[3]))));
                    case "RR" -> addStars(d.restaurants().get(new RestaurantId(f[1])), f[2]);
                    case "C" -> {
                        Customer c = new Customer(new CustomerId(f[1]), dec(f[2]), loc(f[3], f[4]));
                        d.customers().put(c.id(), c);
                    }
                    case "P" -> {
                        DeliveryPartner p = new DeliveryPartner(new PartnerId(f[1]), dec(f[2]), loc(f[3], f[4]));
                        if (f[5].equals("BUSY")) p.tryReserve();
                        d.partners().put(p.id(), p);
                    }
                    case "PR" -> addStars(d.partners().get(new PartnerId(f[1])), f[2]);
                    case "O" -> {
                        Order o = decodeOrder(d, f);
                        d.orders().put(o.id(), o);
                    }
                    default -> throw new StorageException("Unknown record type '" + f[0] + "'", null);
                }
            }
        } catch (StorageException e) {
            throw new StorageException("Line " + n + ": " + e.getMessage(), e);
        } catch (RuntimeException e) {          // NumberFormat, NPE for dangling reference, validation failures...
            throw new StorageException("Corrupt data at line " + n + ": " + current, e);
        }
        return d;
    }

    private static Order decodeOrder(PlatformData d, String[] f) {
        List<Order.Line> lines = new ArrayList<>();
        for (String part : f[8].split(";")) {
            String[] x = part.split("\\*");
            lines.add(new Order.Line(new MenuItem(dec(x[0]), Money.inr(Long.parseLong(x[2]))), Integer.parseInt(x[1])));
        }
        List<Order.StatusChange> timeline = new ArrayList<>();
        for (String part : f[9].split(";")) {
            String[] x = part.split("@");
            timeline.add(new Order.StatusChange(OrderStatus.valueOf(x[0]), Instant.ofEpochMilli(Long.parseLong(x[1]))));
        }
        DeliveryPartner partner = f[6].equals("-") ? null : require(d.partners().get(new PartnerId(f[6])), f[6]);
        return Order.restore(new OrderId(f[1]),
                require(d.customers().get(new CustomerId(f[2])), f[2]),
                require(d.restaurants().get(new RestaurantId(f[3])), f[3]),
                lines, Money.inr(Long.parseLong(f[4])), OrderStatus.valueOf(f[5]), partner,
                Boolean.parseBoolean(f[7]), timeline);
    }

    private static <T> T require(T value, String id) {
        if (value == null) throw new StorageException("Dangling reference to " + id, null);
        return value;
    }

    private static void addStars(com.khaugully.domain.Rateable target, String csv) {
        require(target, "rating target");
        if (csv.isEmpty()) return;
        for (String s : csv.split(",")) target.rate(new Rating(Integer.parseInt(s)));
    }

    private static String stars(List<Integer> s) { return s.stream().map(String::valueOf).collect(Collectors.joining(",")); }
    private static Location loc(String x, String y) { return new Location(Double.parseDouble(x), Double.parseDouble(y)); }
    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
    private static String dec(String s) { return URLDecoder.decode(s, StandardCharsets.UTF_8); }
}
