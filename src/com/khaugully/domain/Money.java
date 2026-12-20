package com.khaugully.domain;

import com.khaugully.failure.InvalidInputException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Objects;

/**
 * Money is not a number. Immutable value: whole minor units (paise) in a {@code long} plus a currency.
 *
 * <p>Invariants: (1) amount is never negative; (2) arithmetic only between equal currencies;
 * (3) no floating point is ever involved, so 0.10 + 0.20 is exactly 0.30.
 */
public record Money(long paise, Currency currency) implements Comparable<Money> {

    public static final Currency INR = Currency.getInstance("INR");
    public static final Money ZERO = inr(0);

    public Money {
        Objects.requireNonNull(currency, "currency");
        if (paise < 0) throw new InvalidInputException("Money cannot be negative: " + paise + " paise");
    }

    public static Money inr(long paise)  { return new Money(paise, INR); }
    public static Money rupees(long r)   { return inr(Math.multiplyExact(r, 100L)); }

    /** Parses "220", "220.5" or "220.50". More than two decimals is rejected, never rounded. */
    public static Money parse(String text) {
        if (text == null) throw new InvalidInputException("Amount is missing");
        try {
            return inr(new BigDecimal(text.trim()).movePointRight(2).longValueExact());
        } catch (NumberFormatException | ArithmeticException e) {
            throw new InvalidInputException("Not a valid amount (max 2 decimals): " + text);
        }
    }

    public Money plus(Money o) {
        sameCurrency(o);
        return new Money(Math.addExact(paise, o.paise), currency);
    }

    public Money minus(Money o) {
        sameCurrency(o);
        if (o.paise > paise) throw new InvalidInputException("Subtraction would make money negative");
        return new Money(paise - o.paise, currency);
    }

    public Money times(int n) {
        if (n < 0) throw new InvalidInputException("Multiplier must not be negative");
        return new Money(Math.multiplyExact(paise, (long) n), currency);
    }

    /** Scales by a percentage (150 = 1.5x), rounding half-up to the nearest paisa. */
    public Money scale(int percent) {
        if (percent < 0) throw new InvalidInputException("Percentage must not be negative");
        return new Money((Math.multiplyExact(paise, (long) percent) + 50) / 100, currency);
    }

    /** Splits into {@code parts} shares that always add back up to exactly this amount. */
    public List<Money> allocate(int parts) {
        if (parts <= 0) throw new InvalidInputException("Parts must be positive");
        long base = paise / parts, remainder = paise % parts;
        List<Money> shares = new ArrayList<>(parts);
        for (int i = 0; i < parts; i++) shares.add(new Money(base + (i < remainder ? 1 : 0), currency));
        return List.copyOf(shares);
    }

    @Override public int compareTo(Money o) {
        sameCurrency(o);
        return Long.compare(paise, o.paise);
    }

    @Override public String toString() {
        return "%s %d.%02d".formatted(currency.getCurrencyCode(), paise / 100, paise % 100);
    }

    private void sameCurrency(Money o) {
        if (!currency.equals(o.currency))
            throw new InvalidInputException("Currency mismatch: " + currency + " vs " + o.currency);
    }
}
