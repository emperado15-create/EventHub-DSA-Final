package eventhub.test;

import java.nio.file.Path;

/** Entry point: runs every registered test, prints a summary, and writes test-results/results.csv. */
public final class AllTests {
    private AllTests() { }

    public static void main(String[] args) throws Exception {
        TestRunner runner = new TestRunner();
        DataStructureTests.register(runner);
        ServiceTests.register(runner);
        AlgorithmTests.register(runner);
        PersistenceTests.register(runner);
        runner.printSummary();
        runner.writeCsv(Path.of("test-results", "results.csv"));
        System.out.println("Detailed results written to test-results/results.csv");
        System.exit(runner.failures() == 0 ? 0 : 1);
    }
}
