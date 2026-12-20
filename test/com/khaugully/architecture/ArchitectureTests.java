package com.khaugully.architecture;

import static com.khaugully.testkit.TestKit.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/**
 * Module boundaries enforced by a test, not by good intentions. If a teammate imports a forbidden
 * package, the build fails and names the file. Run from the project root.
 */
public class ArchitectureTests {
    static final Path SRC = Path.of("src/com/khaugully");
    static final String ROOT = "com.khaugully.";

    /** package -> packages it must NOT import */
    static final Map<String, List<String>> FORBIDDEN = new LinkedHashMap<>();
    static {
        List<String> everythingAbove = List.of("dispatch", "pricing", "simulation", "persistence", "service", "app");
        FORBIDDEN.put("failure", Stream.concat(Stream.of("domain", "util"), everythingAbove.stream()).toList());
        FORBIDDEN.put("util", Stream.concat(Stream.of("domain"), everythingAbove.stream()).toList());
        FORBIDDEN.put("domain", everythingAbove);
        FORBIDDEN.put("dispatch", List.of("persistence", "service", "app"));
        FORBIDDEN.put("pricing", List.of("dispatch", "simulation", "persistence", "service", "app"));
        FORBIDDEN.put("simulation", List.of("dispatch", "pricing", "persistence", "service", "app"));
        FORBIDDEN.put("persistence", List.of("dispatch", "pricing", "simulation", "service", "app"));
        FORBIDDEN.put("service", List.of("app"));
    }

    static List<String> imports(Path file) {
        try (Stream<String> lines = Files.lines(file)) {
            return lines.map(String::trim).filter(l -> l.startsWith("import ")).toList();
        } catch (IOException e) { throw new AssertionError("cannot read " + file, e); }
    }

    public static void main(String[] args) {
        section("Dependencies only point downward");
        check(Files.isDirectory(SRC), "run the tests from the project root (src/com/khaugully not found)");
        FORBIDDEN.forEach((pkg, banned) -> test("package '" + pkg + "' imports nothing from " + banned, () -> {
            Path dir = SRC.resolve(pkg);
            if (!Files.isDirectory(dir)) return;                 // member's part not merged yet: nothing to check
            try (Stream<Path> files = Files.walk(dir)) {
                for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList())
                    for (String imp : imports(f))
                        for (String b : banned)
                            check(!imp.startsWith("import " + ROOT + b + ".") && !imp.startsWith("import static " + ROOT + b + "."),
                                    f + " must not depend on '" + b + "': " + imp);
            } catch (IOException e) { throw new AssertionError(e); }
        }));
        finish();
    }
}
