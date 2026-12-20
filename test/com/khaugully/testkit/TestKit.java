package com.khaugully.testkit;

/** Tiny test harness (standard Java only - no JUnit). Each test class has a main() that ends with finish(). */
public final class TestKit {
    private static int passed, failed;
    private TestKit() {}

    public static void section(String title) { System.out.println("\n" + title); }

    /** A test body may throw checked exceptions (sleep, file IO, future.get). */
    @FunctionalInterface public interface Body { void run() throws Exception; }

    public static void test(String name, Body body) {
        try { body.run(); passed++; System.out.println("  PASS  " + name); }
        catch (Throwable t) { failed++; System.out.println("  FAIL  " + name + "  ->  " + t); }
    }

    public static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void equal(Object expected, Object actual, String what) {
        if (!java.util.Objects.equals(expected, actual))
            throw new AssertionError(what + ": expected <" + expected + "> but was <" + actual + ">");
    }

    public static void assertThrows(Class<? extends Throwable> type, Runnable body, String what) {
        try { body.run(); }
        catch (Throwable t) {
            if (type.isInstance(t)) return;
            throw new AssertionError(what + ": expected " + type.getSimpleName() + " but got " + t);
        }
        throw new AssertionError(what + ": expected " + type.getSimpleName() + " but nothing was thrown");
    }

    public static void finish() {
        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        if (failed > 0) System.exit(1);
    }
}
