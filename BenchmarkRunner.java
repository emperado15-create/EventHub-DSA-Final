package eventhub.benchmark;

import eventhub.algo.BinarySearch;
import eventhub.algo.InsertionSort;
import eventhub.algo.MergeSort;
import eventhub.algo.PrefixTree;
import eventhub.ds.ChainedHashTable;
import eventhub.ds.DynamicArray;
import eventhub.ds.EventBST;
import eventhub.ds.SinglyLinkedList;
import eventhub.model.Event;
import eventhub.service.EventCatalogService;
import eventhub.service.EventHubSystem;
import eventhub.service.ReservationService;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Benchmarks of the custom data structures and algorithms.
 *
 * <p>Method: every case is run {@code WARMUPS} times untimed (to let the JIT compile), then timed for several trials with
 * System.nanoTime(). Test data is generated BEFORE the timer starts, from fixed random seeds, so runs are repeatable.
 * Every trial gets freshly built data when the operation changes it. The table reports the median, minimum, maximum and
 * mean of the trials; the median is the headline value because it is not distorted by an occasional slow trial (GC pause,
 * other programs). Results depend on the computer: the environment is written to environment.txt next to the CSV files.</p>
 *
 * <p>Usage: java -cp out eventhub.benchmark.BenchmarkRunner [B1 B2 ... B7A B7B ... | all] [outputFolder]</p>
 */
public final class BenchmarkRunner {
    private BenchmarkRunner() { }

    private static final int WARMUPS = 3;
    private static final long WARMUP_MILLIS = 300;
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 8, 0);
    private static volatile long sink;        // keeps the JIT from deleting work whose result is unused
    private static Path outDir;

    // ------------------------------------------------------------------ measurement
    private record Stats(long median, long min, long max, long mean, int trials) { }

    private static Stats measure(int trials, Supplier<Object> setup, Consumer<Object> timed) {
        // Warm-up (not recorded): at least WARMUPS runs, and keep going until WARMUP_MILLIS have passed, so that
        // very small workloads are also compiled by the JIT before the timed trials start.
        long warmNanos = 0;                                  // only the time spent in the measured code counts, not the setup
        for (int w = 0; w < WARMUPS || (warmNanos < WARMUP_MILLIS * 1_000_000L && w < 60); w++) {
            Object state = setup.get();
            long start = System.nanoTime();
            timed.accept(state);
            warmNanos += System.nanoTime() - start;
        }
        long[] times = new long[trials];
        for (int i = 0; i < trials; i++) {
            Object state = setup.get();
            long start = System.nanoTime();
            timed.accept(state);
            times[i] = System.nanoTime() - start;
        }
        Arrays.sort(times);
        long sum = 0;
        for (long t : times) sum += t;
        long median = times.length % 2 == 1 ? times[times.length / 2]
                : (times[times.length / 2 - 1] + times[times.length / 2]) / 2;
        return new Stats(median, times[0], times[times.length - 1], sum / times.length, trials);
    }

    private static PrintWriter csv;

    private static void open(String id) throws IOException {
        Files.createDirectories(outDir);
        csv = new PrintWriter(Files.newBufferedWriter(outDir.resolve(id + ".csv"), StandardCharsets.UTF_8));
        csv.println("benchmark,variant,scenario,n,ops_per_trial,trials,median_ns_total,min_ns_total,max_ns_total,mean_ns_total,median_ns_per_op,notes");
    }

    private static void row(String id, String variant, String scenario, int n, int ops, Stats s, String notes) {
        double perOp = (double) s.median() / ops;
        csv.printf("%s,\"%s\",\"%s\",%d,%d,%d,%d,%d,%d,%d,%.2f,\"%s\"%n", id, variant.replace("\"", "'"), scenario.replace("\"", "'"), n, ops, s.trials(),
                s.median(), s.min(), s.max(), s.mean(), perOp, notes.replace(',', ';'));
        csv.flush();
        System.out.printf("  %-4s %-34s %-18s n=%-8d median %12.1f ns/op  (%d trials)%n", id, variant, scenario, n, perOp, s.trials());
        System.gc();
    }

    private static void close() {
        csv.close();
    }

    private static int[] shuffled(int n, long seed) {
        int[] a = new int[n];
        for (int i = 0; i < n; i++) a[i] = i;
        Random r = new Random(seed);
        for (int i = n - 1; i > 0; i--) {
            int j = r.nextInt(i + 1);
            int t = a[i]; a[i] = a[j]; a[j] = t;
        }
        return a;
    }

    private static Event event(int k) {
        return new Event(String.format("E%07d", k), "Event " + k, "", T0.plusMinutes(k), 100);
    }

    // ------------------------------------------------------------------ B1: lookup by ID
    private static void b1() throws IOException {
        open("B1");
        System.out.println("B1: find an item by key - linked list scan vs custom hash table vs java.util.HashMap (1,000 lookups per trial)");
        int ops = 1000;
        for (int n : new int[]{1000, 5000, 10000, 50000, 100000}) {
            SinglyLinkedList<Event> list = new SinglyLinkedList<>();
            ChainedHashTable<String, Event> table = new ChainedHashTable<>();
            Map<String, Event> hashMap = new HashMap<>();
            for (int k = 0; k < n; k++) {
                Event e = event(k);
                list.addFirst(e);
                table.put(e.getEventId(), e);
                hashMap.put(e.getEventId(), e);
            }
            String[] keys = new String[ops];
            int[] pick = shuffled(n, 7);
            for (int i = 0; i < ops; i++) keys[i] = String.format("E%07d", pick[i % n]);
            int trials = n >= 50000 ? 9 : 15;
            row("B1", "SinglyLinkedList findFirst", "random existing keys", n, ops,
                    measure(trials, () -> null, s -> { long c = 0; for (String key : keys) c += list.findFirst(e -> e.getEventId().equals(key)).getCapacity(); sink += c; }), "");
            row("B1", "ChainedHashTable get", "random existing keys", n, ops,
                    measure(15, () -> null, s -> { long c = 0; for (String key : keys) c += table.get(key).getCapacity(); sink += c; }),
                    "buckets=" + table.bucketCount() + " load=" + String.format("%.2f", table.loadFactor()) + " maxChain=" + table.maxChainLength());
            row("B1", "java.util.HashMap get (reference)", "random existing keys", n, ops,
                    measure(15, () -> null, s -> { long c = 0; for (String key : keys) c += hashMap.get(key).getCapacity(); sink += c; }), "");
        }
        close();
    }

    // ------------------------------------------------------------------ B2: hash table load factor
    private static void b2() throws IOException {
        open("B2");
        System.out.println("B2: custom hash table lookup time at different load factors (10,000 keys, 10,000 lookups per trial, no rehash)");
        int n = 10000;
        for (double target : new double[]{0.25, 0.5, 0.75, 1.0, 1.5, 2.0}) {
            int buckets = (int) Math.round(n / target);
            ChainedHashTable<String, Integer> table = new ChainedHashTable<>(buckets, target + 10);   // limit high: never rehash
            String[] keys = new String[n];
            for (int k = 0; k < n; k++) {
                keys[k] = String.format("E%07d", k);
                table.put(keys[k], k);
            }
            int[] order = shuffled(n, 3);
            row("B2", "ChainedHashTable get", "load factor " + target, n, n,
                    measure(15, () -> null, s -> { long c = 0; for (int i : order) c += table.get(keys[i]); sink += c; }),
                    "buckets=" + buckets + " actualLoad=" + String.format("%.3f", table.loadFactor()) + " maxChain=" + table.maxChainLength());
        }
        close();
    }

    // ------------------------------------------------------------------ B3 / B4: BST
    private static void b3() throws IOException {
        open("B3");
        System.out.println("B3: binary search tree insert and search - random order vs ascending (skewed) order");
        for (int n : new int[]{1000, 5000, 10000}) {
            Event[] events = new Event[n];
            for (int k = 0; k < n; k++) events[k] = event(k);
            int[] random = shuffled(n, 11);
            for (String order : new String[]{"random insert order", "ascending insert order"}) {
                boolean asc = order.startsWith("asc");
                int trials = asc && n >= 10000 ? 7 : 15;
                EventBST sample = new EventBST();
                for (int i = 0; i < n; i++) { Event e = events[asc ? i : random[i]]; sample.insert(e.key(), e); }
                row("B3", "EventBST insert all", order, n, n,
                        measure(trials, EventBST::new, s -> { EventBST t = (EventBST) s; for (int i = 0; i < n; i++) { Event e = events[asc ? i : random[i]]; t.insert(e.key(), e); } sink += t.size(); }),
                        "heightAfter=" + sample.height());
                int[] probe = shuffled(n, 5);
                row("B3", "EventBST search", order, n, n,
                        measure(15, () -> null, s -> { long c = 0; for (int i : probe) c += sample.search(events[i].key()).getCapacity(); sink += c; }),
                        "height=" + sample.height());
            }
        }
        close();
    }

    private static void b4() throws IOException {
        open("B4");
        System.out.println("B4: binary search tree in-order traversal (build the list of all events)");
        for (int n : new int[]{1000, 10000, 100000}) {
            Event[] events = new Event[n];
            for (int k = 0; k < n; k++) events[k] = event(k);
            EventBST t = new EventBST();
            for (int i : shuffled(n, 13)) t.insert(events[i].key(), events[i]);
            row("B4", "EventBST inOrder", "random insert order", n, n,
                    measure(n >= 100000 ? 9 : 15, () -> null, s -> sink += t.inOrder().size()), "height=" + t.height());
        }
        for (int n : new int[]{1000, 5000, 10000}) {
            EventBST t = new EventBST();
            for (int i = 0; i < n; i++) { Event e = event(i); t.insert(e.key(), e); }
            row("B4", "EventBST inOrder", "ascending insert order (skewed)", n, n,
                    measure(15, () -> null, s -> sink += t.inOrder().size()), "height=" + t.height());
        }
        close();
    }

    // ------------------------------------------------------------------ B5: array append
    private static void b5() throws IOException {
        open("B5");
        System.out.println("B5: appending n items - DynamicArray (starts at 4, doubles) vs pre-sized DynamicArray vs java.util.ArrayList");
        for (int n : new int[]{1000, 10000, 100000, 1000000}) {
            Integer[] values = new Integer[n];
            for (int i = 0; i < n; i++) values[i] = i;
            int trials = n >= 1000000 ? 9 : 15;
            DynamicArray<Integer> probe = new DynamicArray<>();
            for (Integer v : values) probe.add(v);
            row("B5", "DynamicArray add (grows by doubling)", "append n items", n, n,
                    measure(trials, () -> null, s -> { DynamicArray<Integer> a = new DynamicArray<>(); for (Integer v : values) a.add(v); sink += a.size(); }),
                    "resizes=" + probe.resizeCount() + " finalCapacity=" + probe.capacity());
            row("B5", "DynamicArray add (pre-sized, no resize)", "append n items", n, n,
                    measure(trials, () -> null, s -> { DynamicArray<Integer> a = new DynamicArray<>(n); for (Integer v : values) a.add(v); sink += a.size(); }), "resizes=0");
            row("B5", "java.util.ArrayList add (reference)", "append n items", n, n,
                    measure(trials, () -> null, s -> { List<Integer> a = new ArrayList<>(); for (Integer v : values) a.add(v); sink += a.size(); }), "");
        }
        close();
    }

    // ------------------------------------------------------------------ B6: integrated reservation operations
    private static void b6() throws IOException {
        open("B6");
        System.out.println("B6: integrated service operations (no file saving): 1,000 reservations and 1,000 cancellations per trial");
        int ops = 1000;
        for (int events : new int[]{1000, 10000}) {
            int[] startOffsets = shuffled(events, 41);   // scattered start times keep the date tree balanced (B3 measures the skewed case)
            Supplier<Object> setup = () -> {
                EventCatalogService c = new EventCatalogService();
                for (int k = 0; k < events; k++) c.addEvent(String.format("E%05d", k), "Event " + k, "", T0.plusMinutes(startOffsets[k]), 100000);
                ReservationService r = new ReservationService(c, () -> T0);
                for (int s = 0; s < ops; s++) r.signIn("S" + s, "Student " + s);
                return r;
            };
            row("B6", "requestReservation (open event)", "events in catalog", events, ops,
                    measure(15, setup, s -> { ReservationService r = (ReservationService) s; long c = 0;
                        for (int i = 0; i < ops; i++) c += r.requestReservation("S" + i, String.format("E%05d", i % events)).code().ordinal(); sink += c; }),
                    "1000 students, one reservation each");
            Supplier<Object> setupCancel = () -> {
                ReservationService r = (ReservationService) setup.get();
                String[] ids = new String[ops];
                for (int i = 0; i < ops; i++) {
                    r.requestReservation("S" + i, String.format("E%05d", i % events));
                    ids[i] = r.reservationsForStudent("S" + i).get(0).getReservationId();
                }
                return new Object[]{r, ids};
            };
            row("B6", "cancelReservation (oldest first = longest list walk)", "events in catalog", events, ops,
                    measure(15, setupCancel, s -> { Object[] st = (Object[]) s; ReservationService r = (ReservationService) st[0]; String[] ids = (String[]) st[1]; long c = 0;
                        for (String id : ids) c += r.cancelReservation(id).code().ordinal(); sink += c; }),
                    "1000 records in the reservation list");
        }
        close();
    }

    // ------------------------------------------------------------------ B7: sorting
    private static DynamicArray<Integer> data(String scenario, int n, long seed) {
        DynamicArray<Integer> a = new DynamicArray<>(Math.max(1, n));
        Random r = new Random(seed);
        for (int i = 0; i < n; i++) {
            switch (scenario) {
                case "random": a.add(r.nextInt(n * 10)); break;
                case "already sorted": a.add(i); break;
                case "reverse sorted": a.add(n - i); break;
                default: a.add(r.nextInt(10)); break;   // many duplicates: only 10 distinct values
            }
        }
        return a;
    }

    /** B7A = random input (plus merge sort alone on larger inputs); B7B = sorted, reverse-sorted and many-duplicates input. */
    private static void b7(String id) throws IOException {
        open(id);
        System.out.println(id + ": sorting - merge sort vs insertion sort (n items per trial; fresh unsorted copy each trial)");
        String[] scenarios = id.equals("B7A") ? new String[]{"random"} : new String[]{"already sorted", "reverse sorted", "many duplicates"};
        for (String scenario : scenarios) {
            for (int n : new int[]{500, 1000, 2000, 5000, 10000}) {
                for (String algo : new String[]{"MergeSort", "InsertionSort"}) {
                    long[] comparisons = {0};
                    row(id, algo, scenario, n, n,
                            measure(15, () -> data(scenario, n, 17), s -> {
                                @SuppressWarnings("unchecked") DynamicArray<Integer> a = (DynamicArray<Integer>) s;
                                comparisons[0] = algo.equals("MergeSort") ? MergeSort.sort(a, Comparator.naturalOrder()) : InsertionSort.sort(a, Comparator.naturalOrder());
                                sink += a.get(0);
                            }), "comparisons=" + comparisons[0]);
                }
            }
        }
        // merge sort alone on larger inputs (insertion sort would take far too long)
        for (int n : id.equals("B7A") ? new int[]{50000, 100000, 500000} : new int[0]) {
            long[] comparisons = {0};
            row(id, "MergeSort", "random", n, n,
                    measure(n >= 500000 ? 7 : 11, () -> data("random", n, 17), s -> {
                        @SuppressWarnings("unchecked") DynamicArray<Integer> a = (DynamicArray<Integer>) s;
                        comparisons[0] = MergeSort.sort(a, Comparator.naturalOrder());
                        sink += a.get(0);
                    }), "comparisons=" + comparisons[0] + " (merge sort only)");
        }
        close();
    }

    // ------------------------------------------------------------------ B8: binary vs linear search
    private static void b8() throws IOException {
        open("B8");
        System.out.println("B8: finding a title - linear search vs binary search on a sorted array (1,000 hits + 1,000 misses per trial)");
        int ops = 2000;
        for (int n : new int[]{1000, 10000, 100000}) {
            int[] order = shuffled(n, 23);
            DynamicArray<String> unsorted = new DynamicArray<>(n);
            for (int i : order) unsorted.add(String.format("Event title %07d", i));
            DynamicArray<String> sorted = new DynamicArray<>(n);
            for (String s : unsorted) sorted.add(s);
            MergeSort.sort(sorted, String::compareToIgnoreCase);
            String[] queries = new String[ops];
            int[] pick = shuffled(n, 29);
            for (int i = 0; i < ops; i++) {
                queries[i] = i < ops / 2 ? String.format("Event title %07d", pick[i % n]) : String.format("Missing title %07d", pick[i % n]);
            }
            row("B8", "Linear search (DynamicArray.indexOf)", "hits and misses", n, ops,
                    measure(n >= 100000 ? 5 : 11, () -> null, s -> { long c = 0; for (String q : queries) c += unsorted.indexOf(x -> x.equalsIgnoreCase(q)); sink += c; }), "");
            row("B8", "Binary search (sorted array)", "hits and misses", n, ops,
                    measure(15, () -> null, s -> { long c = 0; for (String q : queries) c += BinarySearch.firstIndexOf(sorted, q, (e, k) -> e.compareToIgnoreCase(k)); sink += c; }), "");
            row("B8", "Build the sorted index (merge sort, once)", "sort n titles", n, 1,
                    measure(n >= 100000 ? 7 : 11, () -> { DynamicArray<String> c = new DynamicArray<>(n); for (String x : unsorted) c.add(x); return c; },
                            s -> { @SuppressWarnings("unchecked") DynamicArray<String> c = (DynamicArray<String>) s; MergeSort.sort(c, String::compareToIgnoreCase); sink += c.size(); }), "cost paid once, then reused until the catalog changes");
        }
        close();
    }

    // ------------------------------------------------------------------ B9: prefix tree vs linear scan
    private static void b9() throws IOException {
        open("B9");
        System.out.println("B9: title-word prefix search - prefix tree vs linear scan that splits every title into words");
        String[] vocab = {"data", "database", "java", "javascript", "python", "workshop", "seminar", "talk", "forum", "summit", "career",
            "research", "writing", "design", "mobile", "cloud", "cyber", "security", "intro", "advanced", "basics", "leadership", "student",
            "campus", "festival", "robotics", "web", "app", "lab", "networking", "algorithms", "structures", "testing", "project", "innovation",
            "entrepreneurship", "wellness", "sports", "music", "art", "science", "engineering", "mathematics", "physics", "chemistry", "biology"};
        int queries = 20;
        for (int n : new int[]{1000, 10000, 50000}) {
            Random r = new Random(31);
            DynamicArray<Event> events = new DynamicArray<>(n);
            for (int k = 0; k < n; k++) {
                String title = vocab[r.nextInt(vocab.length)] + " " + vocab[r.nextInt(vocab.length)] + " " + vocab[r.nextInt(vocab.length)] + " " + k;
                events.add(new Event(String.format("E%07d", k), title, "", T0.plusMinutes(k), 100));
            }
            PrefixTree<Event> tree = new PrefixTree<>(Event::getEventId);
            for (Event e : events) for (String w : PrefixTree.tokenize(e.getTitle())) tree.insert(w, e);
            String[] prefixes = new String[queries];
            for (int i = 0; i < queries; i++) { String w = vocab[r.nextInt(vocab.length)]; prefixes[i] = w.substring(0, 3); }
            // correctness check (not timed): both methods must find the same events
            for (String p : prefixes) {
                int viaTree = tree.findByPrefix(p, 0).size();
                int viaScan = 0;
                for (Event e : events) { for (String w : PrefixTree.tokenize(e.getTitle())) { if (w.startsWith(p)) { viaScan++; break; } } }
                if (viaTree != viaScan) throw new IllegalStateException("prefix tree and scan disagree for '" + p + "': " + viaTree + " vs " + viaScan);
            }
            row("B9", "Linear scan (tokenize each title)", "3-letter prefixes", n, queries,
                    measure(n >= 50000 ? 5 : 11, () -> null, s -> { long c = 0; for (String p : prefixes) for (Event e : events) { for (String w : PrefixTree.tokenize(e.getTitle())) { if (w.startsWith(p)) { c++; break; } } } sink += c; }), "");
            row("B9", "PrefixTree findByPrefix", "3-letter prefixes", n, queries,
                    measure(15, () -> null, s -> { long c = 0; for (String p : prefixes) c += tree.findByPrefix(p, 0).size(); sink += c; }), "nodes=" + tree.nodeCount() + " words=" + tree.wordCount());
            row("B9", "PrefixTree findByPrefix, first 8 only (autocomplete)", "3-letter prefixes", n, queries,
                    measure(15, () -> null, s -> { long c = 0; for (String p : prefixes) c += tree.findByPrefix(p, 8).size(); sink += c; }), "");
            row("B9", "Build the prefix tree (once)", "insert all title words", n, 1,
                    measure(n >= 50000 ? 5 : 9, () -> new PrefixTree<Event>(Event::getEventId),
                            s -> { @SuppressWarnings("unchecked") PrefixTree<Event> t = (PrefixTree<Event>) s; for (Event e : events) for (String w : PrefixTree.tokenize(e.getTitle())) t.insert(w, e); sink += t.nodeCount(); }),
                    "cost paid once, then updated per event change");
        }
        close();
    }

    // ------------------------------------------------------------------ B10: persistence
    private static void b10() throws IOException {
        open("B10");
        System.out.println("B10: saving and loading all CSV files (disk speed dependent)");
        for (int events : new int[]{100, 1000, 5000}) {
            Path dir = Files.createTempDirectory("eventhub-bench");
            try {
                EventHubSystem system = new EventHubSystem(dir, () -> T0, false);
                for (int k = 0; k < events; k++) system.addEvent(String.format("E%05d", k), "Event " + k, "Description " + k, T0.plusMinutes(k), 50);
                for (int s = 0; s < events; s++) system.signIn("S" + s, "Student " + s);
                for (int s = 0; s < events; s++) { system.requestReservation("S" + s, String.format("E%05d", s)); system.requestReservation("S" + s, String.format("E%05d", (s + 1) % events)); }
                row("B10", "EventHubSystem.save()", "events=n, students=n, reservations=2n", events, 1,
                        measure(7, () -> null, s -> sink += system.save().code().ordinal()), "files rewritten completely on every save");
                row("B10", "EventHubSystem.load()", "events=n, students=n, reservations=2n", events, 1,
                        measure(7, () -> new EventHubSystem(dir, () -> T0, false), s -> sink += ((EventHubSystem) s).load().loaded() ? 1 : 0), "includes rebuilding every structure");
            } finally {
                try (Stream<Path> walk = Files.walk(dir)) { walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
            }
        }
        close();
    }

    // ------------------------------------------------------------------ main
    private static void writeEnvironment() throws IOException {
        Files.createDirectories(outDir);
        Runtime rt = Runtime.getRuntime();
        String text = "Benchmark environment\n"
                + "Date: " + LocalDateTime.now() + "\n"
                + "Java version: " + System.getProperty("java.version") + " (" + System.getProperty("java.vm.name") + ", " + System.getProperty("java.vendor") + ")\n"
                + "Operating system: " + System.getProperty("os.name") + " " + System.getProperty("os.version") + " (" + System.getProperty("os.arch") + ")\n"
                + "Available processors: " + rt.availableProcessors() + "\n"
                + "Maximum heap: " + rt.maxMemory() / (1024 * 1024) + " MB\n"
                + "Warm-up per case: at least " + WARMUPS + " runs and at least " + WARMUP_MILLIS + " ms of executing the measured code (not recorded)\n"
                + "Timing: System.nanoTime(); median of the timed trials is the headline value\n";
        Files.writeString(outDir.resolve("environment.txt"), text, StandardCharsets.UTF_8);
        System.out.print(text);
    }

    public static void main(String[] args) throws Exception {
        List<String> ids = new ArrayList<>();
        outDir = Path.of("benchmark-results");
        for (String a : args) {
            if (a.matches("(?i)all|B\\d+[AB]?")) ids.add(a.toUpperCase());
            else outDir = Path.of(a);
        }
        if (ids.isEmpty() || ids.contains("ALL")) ids = List.of("B1", "B2", "B3", "B4", "B5", "B6", "B7A", "B7B", "B8", "B9", "B10");
        List<String> toRun = ids;
        writeEnvironment();
        Throwable[] failure = new Throwable[1];
        // run in a thread with a large stack: skewed trees recurse as deep as they are tall
        Thread worker = new Thread(null, () -> {
            try {
                for (String id : toRun) {
                    switch (id) {
                        case "B1": b1(); break;
                        case "B2": b2(); break;
                        case "B3": b3(); break;
                        case "B4": b4(); break;
                        case "B5": b5(); break;
                        case "B6": b6(); break;
                        case "B7A": b7("B7A"); break;
                        case "B7B": b7("B7B"); break;
                        case "B8": b8(); break;
                        case "B9": b9(); break;
                        case "B10": b10(); break;
                        default: System.out.println("Unknown benchmark " + id);
                    }
                }
            } catch (Throwable t) {
                failure[0] = t;
            }
        }, "benchmark", 512L * 1024 * 1024);
        worker.start();
        worker.join();
        if (failure[0] != null) {
            failure[0].printStackTrace();
            System.exit(1);
        }
        System.out.println("Done. CSV files are in " + outDir.toAbsolutePath());
    }
}
