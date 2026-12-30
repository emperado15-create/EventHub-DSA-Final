package eventhub.test;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal dependency-free test runner. Each test supplies its identifier, the manuscript test
 * it relates to, a description of the input, the expected result, and a body that performs the
 * real operations, asserts, and returns a text describing what actually happened.
 * Results are printed and can be written to CSV for the test-results appendix.
 */
public final class TestRunner {
    /** Test body: performs assertions and returns the observed (actual) result as text. */
    public interface Body {
        String run() throws Exception;
    }

    public record Result(String id, String area, String manuscriptTc, String input,
                         String expected, String actual, String status) { }

    private final List<Result> results = new ArrayList<>();

    public void test(String id, String area, String manuscriptTc, String input, String expected, Body body) {
        String actual;
        String status;
        try {
            actual = body.run();
            status = "PASS";
        } catch (AssertionError e) {
            actual = "ASSERTION FAILED: " + e.getMessage();
            status = "FAIL";
        } catch (Exception e) {
            actual = "UNEXPECTED " + e.getClass().getSimpleName() + ": " + e.getMessage();
            status = "FAIL";
        }
        results.add(new Result(id, area, manuscriptTc, input, expected, actual, status));
    }

    public List<Result> results() { return results; }

    public int failures() {
        int n = 0;
        for (Result r : results) {
            if (r.status().equals("FAIL")) n++;
        }
        return n;
    }

    public void printSummary() {
        for (Result r : results) {
            System.out.printf("%-8s %-5s %-18s %s%n", r.id(), r.status(), r.area(),
                    r.status().equals("PASS") ? "" : r.actual());
        }
        System.out.printf("%nTotal: %d   Passed: %d   Failed: %d%n",
                results.size(), results.size() - failures(), failures());
    }

    public void writeCsv(Path file) throws IOException {
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(file, StandardCharsets.UTF_8))) {
            w.println("Test ID,Area,Manuscript test,Input,Expected,Actual,Status");
            for (Result r : results) {
                w.println(String.join(",", q(r.id()), q(r.area()), q(r.manuscriptTc()),
                        q(r.input()), q(r.expected()), q(r.actual()), q(r.status())));
            }
        }
    }

    private static String q(String s) {
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
