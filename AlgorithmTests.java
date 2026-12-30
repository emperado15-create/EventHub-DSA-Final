package eventhub.test;

import eventhub.algo.BinarySearch;
import eventhub.algo.InsertionSort;
import eventhub.algo.MergeSort;
import eventhub.algo.PrefixTree;
import eventhub.ds.DynamicArray;
import eventhub.model.Event;
import eventhub.service.EventCatalogService;
import eventhub.service.EventCatalogService.SortField;
import eventhub.service.ReservationService;
import eventhub.service.Result;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/**
 * Tests of the Final Term algorithms: merge sort, binary search, prefix tree, the insertion-sort baseline,
 * and their integration into EventCatalogService. Reference results (java.util sorting, brute-force scans)
 * are used ONLY to check answers; the system itself uses the custom implementations.
 */
public final class AlgorithmTests {
    private AlgorithmTests() { }

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 20, 9, 0);

    private record Rec(int key, int seq) { }

    private static DynamicArray<Integer> ints(int[] values) {
        DynamicArray<Integer> a = new DynamicArray<>();
        for (int v : values) a.add(v);
        return a;
    }

    private static String show(DynamicArray<Integer> a, int max) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < Math.min(a.size(), max); i++) {
            if (i > 0) sb.append(", ");
            sb.append(a.get(i));
        }
        if (a.size() > max) sb.append(", ...");
        return sb.append("]").toString();
    }

    private static void requireSorted(DynamicArray<Integer> a) {
        for (int i = 1; i < a.size(); i++) {
            Check.isTrue(a.get(i - 1) <= a.get(i), "not sorted at index " + i);
        }
    }

    private static String ids(DynamicArray<Event> list) {
        List<String> out = new ArrayList<>();
        for (Event e : list) out.add(e.getEventId());
        return out.toString();
    }

    private static Set<String> idSet(DynamicArray<Event> list) {
        Set<String> out = new TreeSet<>();
        for (Event e : list) out.add(e.getEventId());
        return out;
    }

    public static void register(TestRunner t) {
        mergeSortTests(t);
        binarySearchTests(t);
        prefixTreeTests(t);
        integrationTests(t);
    }

    // ---------------------------------------------------------------- MergeSort
    private static void mergeSortTests(TestRunner t) {
        t.test("AL-01", "MergeSort", "-", "Sort 1,000 random integers (seed 11)",
                "Result equals the reference sort; size unchanged", () -> {
            Random rnd = new Random(11);
            int[] raw = new int[1000];
            for (int i = 0; i < raw.length; i++) raw[i] = rnd.nextInt(10_000);
            DynamicArray<Integer> a = ints(raw);
            long cmp = MergeSort.sort(a, Comparator.naturalOrder());
            int[] expected = raw.clone();
            Arrays.sort(expected);
            for (int i = 0; i < expected.length; i++) Check.equal(expected[i], a.get(i), "index " + i);
            return "1000 items sorted correctly with " + cmp + " comparisons; first=" + a.get(0) + ", last=" + a.get(999);
        });
        t.test("AL-02", "MergeSort", "-", "Already sorted array of 1,024 items",
                "Exactly n-1 = 1023 comparisons (halves already in order, merges skipped)", () -> {
            int[] raw = new int[1024];
            for (int i = 0; i < raw.length; i++) raw[i] = i;
            DynamicArray<Integer> a = ints(raw);
            long cmp = MergeSort.sort(a, Comparator.naturalOrder());
            requireSorted(a);
            Check.equal(1023L, cmp, "comparisons");
            return "comparisons=" + cmp;
        });
        t.test("AL-03", "MergeSort", "-", "Reverse sorted array of 1,024 items",
                "Sorted; comparisons within n*log2(n) = 10,240", () -> {
            int[] raw = new int[1024];
            for (int i = 0; i < raw.length; i++) raw[i] = 1024 - i;
            DynamicArray<Integer> a = ints(raw);
            long cmp = MergeSort.sort(a, Comparator.naturalOrder());
            requireSorted(a);
            Check.isTrue(cmp <= 10_240, "comparisons " + cmp);
            return "sorted; comparisons=" + cmp + " (bound 10240); first=" + a.get(0) + ", last=" + a.get(1023);
        });
        t.test("AL-04", "MergeSort", "-", "500 items that are all equal",
                "Unchanged order; n-1 = 499 comparisons", () -> {
            DynamicArray<Rec> a = new DynamicArray<>();
            for (int i = 0; i < 500; i++) a.add(new Rec(7, i));
            long cmp = MergeSort.sort(a, Comparator.comparingInt(Rec::key));
            for (int i = 0; i < 500; i++) Check.equal(i, a.get(i).seq(), "seq " + i);
            Check.equal(499L, cmp, "comparisons");
            return "all-equal input kept original order; comparisons=" + cmp;
        });
        t.test("AL-05", "MergeSort", "-", "Stability: 2,000 records with only 10 distinct keys, ascending and descending",
                "Records with equal keys keep their original relative order in both directions", () -> {
            Random rnd = new Random(5);
            Rec[] original = new Rec[2000];
            for (int i = 0; i < original.length; i++) original[i] = new Rec(rnd.nextInt(10), i);
            for (boolean descending : new boolean[]{false, true}) {
                DynamicArray<Rec> a = new DynamicArray<>();
                for (Rec r : original) a.add(r);
                Comparator<Rec> byKey = Comparator.comparingInt(Rec::key);
                MergeSort.sort(a, descending ? byKey.reversed() : byKey);
                for (int i = 1; i < a.size(); i++) {
                    Rec p = a.get(i - 1);
                    Rec q = a.get(i);
                    int c = descending ? Integer.compare(q.key(), p.key()) : Integer.compare(p.key(), q.key());
                    Check.isTrue(c <= 0, "key order at " + i);
                    if (p.key() == q.key()) Check.isTrue(p.seq() < q.seq(), "stability broken at " + i);
                }
            }
            return "ascending and descending: key order correct and equal keys kept their original order";
        });
        t.test("AL-06", "MergeSort", "-", "Sizes 0, 1, 2, 3, 7 and null arguments",
                "No failure; correct order; null array/comparator rejected", () -> {
            Check.equal(0L, MergeSort.sort(new DynamicArray<Integer>(), Comparator.naturalOrder()), "empty");
            Check.equal(0L, MergeSort.sort(ints(new int[]{5}), Comparator.naturalOrder()), "single");
            DynamicArray<Integer> two = ints(new int[]{2, 1});
            MergeSort.sort(two, Comparator.naturalOrder());
            Check.equal("[1, 2]", show(two, 10), "two");
            DynamicArray<Integer> three = ints(new int[]{3, 1, 2});
            MergeSort.sort(three, Comparator.naturalOrder());
            Check.equal("[1, 2, 3]", show(three, 10), "three");
            DynamicArray<Integer> seven = ints(new int[]{4, 7, 1, 3, 6, 2, 5});
            MergeSort.sort(seven, Comparator.naturalOrder());
            Check.equal("[1, 2, 3, 4, 5, 6, 7]", show(seven, 10), "seven");
            Check.throwsException(IllegalArgumentException.class, () -> MergeSort.sort(null, Comparator.<Integer>naturalOrder()), "null array");
            Check.throwsException(IllegalArgumentException.class, () -> MergeSort.sort(new DynamicArray<Integer>(), null), "null comparator");
            return "sizes 0,1,2,3,7 handled; null array and comparator rejected";
        });
        t.test("AL-07", "MergeSort", "-", "Strings with mixed case, sorted ignoring case",
                "[apple, Banana, cherry, Date]", () -> {
            DynamicArray<String> a = new DynamicArray<>();
            for (String s : new String[]{"cherry", "Date", "apple", "Banana"}) a.add(s);
            MergeSort.sort(a, String::compareToIgnoreCase);
            String r = a.get(0) + ", " + a.get(1) + ", " + a.get(2) + ", " + a.get(3);
            Check.equal("apple, Banana, cherry, Date", r, "order");
            return "[" + r + "]";
        });
        t.test("AL-08", "MergeSort", "-", "4,096 random items: comparison count versus the n*ceil(log2 n) bound",
                "At most 4096*12 = 49,152 comparisons", () -> {
            Random rnd = new Random(99);
            int[] raw = new int[4096];
            for (int i = 0; i < raw.length; i++) raw[i] = rnd.nextInt();
            DynamicArray<Integer> a = ints(raw);
            long cmp = MergeSort.sort(a, Comparator.naturalOrder());
            requireSorted(a);
            Check.isTrue(cmp <= 49_152L, "comparisons " + cmp);
            return "comparisons=" + cmp + " (bound 49152)";
        });
        t.test("AL-09", "InsertionSort (baseline)", "-", "Insertion sort on random, sorted, and reverse-sorted 1,000 items",
                "Same result as merge sort; n-1 comparisons when sorted; n(n-1)/2 = 499,500 when reversed", () -> {
            Random rnd = new Random(3);
            int[] raw = new int[1000];
            for (int i = 0; i < raw.length; i++) raw[i] = rnd.nextInt(500);
            DynamicArray<Integer> a = ints(raw);
            DynamicArray<Integer> b = ints(raw);
            InsertionSort.sort(a, Comparator.naturalOrder());
            MergeSort.sort(b, Comparator.naturalOrder());
            for (int i = 0; i < 1000; i++) Check.equal(b.get(i), a.get(i), "same as merge sort " + i);
            int[] sorted = new int[1000];
            int[] reversed = new int[1000];
            for (int i = 0; i < 1000; i++) { sorted[i] = i; reversed[i] = 1000 - i; }
            long onSorted = InsertionSort.sort(ints(sorted), Comparator.naturalOrder());
            long onReversed = InsertionSort.sort(ints(reversed), Comparator.naturalOrder());
            Check.equal(999L, onSorted, "sorted comparisons");
            Check.equal(499_500L, onReversed, "reversed comparisons");
            return "matches merge sort; comparisons sorted=" + onSorted + ", reversed=" + onReversed;
        });
        t.test("AL-24", "InsertionSort (baseline)", "-", "Stability: 1,000 records with 8 distinct keys",
                "Equal keys keep their original relative order", () -> {
            Random rnd = new Random(24);
            DynamicArray<Rec> a = new DynamicArray<>();
            for (int i = 0; i < 1000; i++) a.add(new Rec(rnd.nextInt(8), i));
            InsertionSort.sort(a, Comparator.comparingInt(Rec::key));
            for (int i = 1; i < a.size(); i++) {
                Check.isTrue(a.get(i - 1).key() <= a.get(i).key(), "key order at " + i);
                if (a.get(i - 1).key() == a.get(i).key()) Check.isTrue(a.get(i - 1).seq() < a.get(i).seq(), "stability at " + i);
            }
            return "1000 records sorted; equal keys kept original order";
        });
    }

    // ---------------------------------------------------------------- BinarySearch
    private static void binarySearchTests(TestRunner t) {
        t.test("AL-10", "BinarySearch", "-", "Find first, middle, last and every item in [2,4,...,2000]",
                "Each found at its own index", () -> {
            DynamicArray<Integer> a = new DynamicArray<>();
            for (int i = 1; i <= 1000; i++) a.add(i * 2);
            for (int i = 0; i < 1000; i++) {
                Check.equal(i, BinarySearch.firstIndexOf(a, (i + 1) * 2, (e, k) -> Integer.compare(e, k)), "key " + (i + 1) * 2);
            }
            return "all 1000 present keys found at the correct index (first=0, middle=499, last=999)";
        });
        t.test("AL-11", "BinarySearch", "TC-07", "Missing keys: below all, above all, in a gap; empty array; one-item array",
                "-1 for every missing key; no failure on empty array", () -> {
            DynamicArray<Integer> a = ints(new int[]{10, 20, 30, 40});
            java.util.function.ToIntBiFunction<Integer, Integer> cmp = (e, k) -> Integer.compare(e, k);
            Check.equal(-1, BinarySearch.firstIndexOf(a, 5, cmp), "below");
            Check.equal(-1, BinarySearch.firstIndexOf(a, 99, cmp), "above");
            Check.equal(-1, BinarySearch.firstIndexOf(a, 25, cmp), "gap");
            Check.equal(-1, BinarySearch.firstIndexOf(new DynamicArray<Integer>(), 1, cmp), "empty");
            DynamicArray<Integer> one = ints(new int[]{7});
            Check.equal(0, BinarySearch.firstIndexOf(one, 7, cmp), "single hit");
            Check.equal(-1, BinarySearch.firstIndexOf(one, 8, cmp), "single miss");
            return "below/above/gap/empty/single-miss all returned -1; single-hit returned 0";
        });
        t.test("AL-12", "BinarySearch", "-", "Duplicates [1,2,2,2,2,3]: leftmost match and insertion points",
                "firstIndexOf(2)=1; lowerBound: 0->0, 2->1, 3->5, 4->6", () -> {
            DynamicArray<Integer> a = ints(new int[]{1, 2, 2, 2, 2, 3});
            java.util.function.ToIntBiFunction<Integer, Integer> cmp = (e, k) -> Integer.compare(e, k);
            Check.equal(1, BinarySearch.firstIndexOf(a, 2, cmp), "leftmost");
            Check.equal(0, BinarySearch.lowerBound(a, 0, cmp), "lb 0");
            Check.equal(1, BinarySearch.lowerBound(a, 2, cmp), "lb 2");
            Check.equal(5, BinarySearch.lowerBound(a, 3, cmp), "lb 3");
            Check.equal(6, BinarySearch.lowerBound(a, 4, cmp), "lb 4");
            return "leftmost index of 2 is 1; lowerBound results 0,1,5,6";
        });
        t.test("AL-13", "BinarySearch", "-", "100,000 sorted even numbers: all present keys and 1,000 absent odd keys",
                "Every present key found at its index; every absent key -1", () -> {
            DynamicArray<Integer> a = new DynamicArray<>();
            for (int i = 0; i < 100_000; i++) a.add(i * 2);
            java.util.function.ToIntBiFunction<Integer, Integer> cmp = (e, k) -> Integer.compare(e, k);
            for (int i = 0; i < 100_000; i++) Check.equal(i, BinarySearch.firstIndexOf(a, i * 2, cmp), "present " + i);
            Random rnd = new Random(8);
            for (int i = 0; i < 1000; i++) Check.equal(-1, BinarySearch.firstIndexOf(a, rnd.nextInt(100_000) * 2 + 1, cmp), "absent");
            return "100000 present keys found; 1000 absent keys returned -1";
        });
        t.test("AL-14", "BinarySearch", "-", "Count comparisons on 100,000 items",
                "At most 18 comparisons per search (about log2 n)", () -> {
            DynamicArray<Integer> a = new DynamicArray<>();
            for (int i = 0; i < 100_000; i++) a.add(i);
            int[] count = {0};
            java.util.function.ToIntBiFunction<Integer, Integer> counting = (e, k) -> { count[0]++; return Integer.compare(e, k); };
            int worst = 0;
            Random rnd = new Random(2);
            for (int i = 0; i < 2000; i++) {
                count[0] = 0;
                BinarySearch.firstIndexOf(a, rnd.nextInt(120_000), counting);
                worst = Math.max(worst, count[0]);
            }
            Check.isTrue(worst <= 18, "worst " + worst);
            return "worst case over 2000 searches = " + worst + " comparisons (log2(100000) is about 16.6)";
        });
    }

    // ---------------------------------------------------------------- PrefixTree
    private static PrefixTree<String> stringTree() {
        return new PrefixTree<>(s -> s);
    }

    private static String list(DynamicArray<String> a) {
        List<String> out = new ArrayList<>();
        for (String s : a) out.add(s);
        return out.toString();
    }

    private static void prefixTreeTests(TestRunner t) {
        t.test("AL-15", "PrefixTree", "-", "Words data, database, datum, jav, java (value = the word); prefix queries dat / data / j / z / empty",
                "[data, database, datum]; [data, database]; [jav, java]; []; all five in alphabetical order", () -> {
            PrefixTree<String> p = stringTree();
            for (String w : new String[]{"java", "datum", "data", "jav", "database"}) p.insert(w, w);
            Check.equal("[data, database, datum]", list(p.findByPrefix("dat", 0)), "dat");
            Check.equal("[data, database]", list(p.findByPrefix("data", 0)), "data");
            Check.equal("[jav, java]", list(p.findByPrefix("j", 0)), "j");
            Check.equal("[]", list(p.findByPrefix("z", 0)), "z");
            Check.equal("[]", list(p.findByPrefix("databases", 0)), "longer than any word");
            Check.equal("[data, database, datum, jav, java]", list(p.findByPrefix("", 0)), "empty prefix");
            return "prefix results are complete and in alphabetical word order; unknown prefixes return nothing";
        });
        t.test("AL-16", "PrefixTree", "-", "Shared prefixes: insert data and database",
                "8 nodes (d,a,t,a,b,a,s,e), 2 words, 2 entries", () -> {
            PrefixTree<String> p = stringTree();
            p.insert("data", "data");
            Check.equal(4, p.nodeCount(), "after data");
            p.insert("database", "database");
            Check.equal(8, p.nodeCount(), "after database");
            Check.equal(2, p.wordCount(), "words");
            Check.equal(2, p.entryCount(), "entries");
            return "nodes=" + p.nodeCount() + ", words=" + p.wordCount() + ", entries=" + p.entryCount()
                    + " (the common prefix 'data' is stored once)";
        });
        t.test("AL-17", "PrefixTree", "-", "Insert 'Data' (capital), 'DATA ' with spaces; query 'DA'",
                "Case and surrounding spaces are normalized; one word, one entry per distinct value", () -> {
            PrefixTree<String> p = stringTree();
            p.insert("Data", "v1");
            p.insert("  DATA ", "v1");
            Check.equal(1, p.wordCount(), "words");
            Check.equal(1, p.entryCount(), "same pair stored once");
            Check.equal("[v1]", list(p.findByPrefix("DA", 0)), "query");
            Check.isTrue(p.contains("data", "v1"), "contains");
            return "'Data' and '  DATA ' map to the same word; query 'DA' found v1";
        });
        t.test("AL-18", "PrefixTree", "-", "Remove database, then data, then absent words/values",
                "Pruning: nodes back to 4 then 0; absent removals return false", () -> {
            PrefixTree<String> p = stringTree();
            p.insert("data", "A");
            p.insert("database", "B");
            Check.isTrue(p.remove("database", "B"), "remove database");
            Check.equal(4, p.nodeCount(), "pruned to data");
            Check.equal("[A]", list(p.findByPrefix("data", 0)), "data kept");
            Check.isTrue(!p.remove("database", "B"), "remove again");
            Check.isTrue(!p.remove("data", "WRONG"), "wrong value");
            Check.isTrue(!p.remove("zzz", "A"), "absent word");
            Check.isTrue(p.remove("data", "A"), "remove data");
            Check.equal(0, p.nodeCount(), "all pruned");
            Check.isTrue(p.isEmpty(), "empty");
            return "pruning removed nodes (8 -> 4 -> 0); the 3 absent removals returned false";
        });
        t.test("AL-19", "PrefixTree", "-", "Same value under two words, two values under one word, with limits",
                "Each value reported once; limit respected", () -> {
            PrefixTree<String> p = stringTree();
            p.insert("alpha", "E1");
            p.insert("alphabet", "E1");
            p.insert("alpha", "E2");
            Check.equal(2, p.findByPrefix("alp", 0).size(), "dedupe");
            Check.equal(1, p.findByPrefix("alp", 1).size(), "limit 1");
            Check.equal(2, p.findByPrefix("alp", 5).size(), "limit above count");
            Check.equal(3, p.entryCount(), "entries");
            return "E1 (under 2 words) and E2 each reported once; limit 1 returned 1";
        });
        t.test("AL-20", "PrefixTree", "-", "tokenize: punctuation, repeated words, digits, accents, null, blank",
                "Distinct lower-case words split at non-alphanumeric characters", () -> {
            Check.equal("[career, talk, software, engineering, 101]",
                    list(PrefixTree.tokenize("Career Talk: Software-Engineering 101, talk")), "mixed");
            Check.equal("[]", list(PrefixTree.tokenize(null)), "null");
            Check.equal("[]", list(PrefixTree.tokenize("  ,.; ")), "blank");
            Check.equal("[caf\u00e9, \u00fcn\u00ef]", list(PrefixTree.tokenize("Caf\u00e9 \u00dcn\u00ef")), "accents");
            return "tokenization handled punctuation, duplicates, digits, accents, null and blank text";
        });
        t.test("AL-21", "PrefixTree", "TC-02", "Insert a blank word or a null value",
                "IllegalArgumentException; tree unchanged", () -> {
            PrefixTree<String> p = stringTree();
            Check.throwsException(IllegalArgumentException.class, () -> p.insert("  ", "x"), "blank word");
            Check.throwsException(IllegalArgumentException.class, () -> p.insert(null, "x"), "null word");
            Check.throwsException(IllegalArgumentException.class, () -> p.insert("word", null), "null value");
            Check.equal(0, p.nodeCount(), "nodes");
            return "3 invalid inserts rejected; tree still empty";
        });
        t.test("AL-22", "PrefixTree", "-", "5,000 random words (seed 21); exact lookups and 300 random prefixes compared with a brute-force scan",
                "Every word retrievable; every prefix result set equals the brute-force result", () -> {
            Random rnd = new Random(21);
            Set<String> words = new TreeSet<>();
            while (words.size() < 5000) {
                int len = 3 + rnd.nextInt(8);
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < len; i++) sb.append((char) ('a' + rnd.nextInt(6)));  // small alphabet -> many shared prefixes
                words.add(sb.toString());
            }
            PrefixTree<String> p = stringTree();
            for (String w : words) p.insert(w, w);
            for (String w : words) Check.isTrue(p.contains(w, w), "contains " + w);
            Check.equal(5000, p.wordCount(), "word count");
            for (int q = 0; q < 300; q++) {
                int len = 1 + rnd.nextInt(3);
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < len; i++) sb.append((char) ('a' + rnd.nextInt(6)));
                String prefix = sb.toString();
                List<String> expected = new ArrayList<>();
                for (String w : words) if (w.startsWith(prefix)) expected.add(w);   // TreeSet order = alphabetical
                Check.equal(expected.toString(), list(p.findByPrefix(prefix, 0)), "prefix " + prefix);
            }
            return "5000 words stored in " + p.nodeCount() + " nodes; 300 prefix queries matched brute force exactly";
        });
        t.test("AL-23", "PrefixTree", "-", "Characters outside a-z: 'naïve', 'a-b', digits",
                "Stored and found by prefix like any other character", () -> {
            PrefixTree<String> p = stringTree();
            p.insert("na\u00efve", "1");
            p.insert("a-b", "2");
            p.insert("2026", "3");
            Check.equal("[1]", list(p.findByPrefix("na\u00ef", 0)), "accent");
            Check.equal("[2]", list(p.findByPrefix("a-", 0)), "hyphen");
            Check.equal("[3]", list(p.findByPrefix("20", 0)), "digits");
            return "accented, hyphenated and numeric words found by prefix";
        });
    }

    // ---------------------------------------------------------------- integration into the catalog
    private static EventCatalogService catalog(String[][] rows) {
        EventCatalogService c = new EventCatalogService();
        int day = 1;
        for (String[] r : rows) {
            Result res = c.addEvent(r[0], r[1], "", T0.plusDays(day++), Integer.parseInt(r[2]));
            Check.isTrue(res.isSuccess(), "setup " + r[0] + ": " + res.message());
        }
        return c;
    }

    private static void integrationTests(TestRunner t) {
        t.test("SV-28", "Sort integration", "-", "Sort by capacity (ties) and by title, ascending and descending; catalog order afterwards",
                "Capacity ties keep insertion order (stable) in both directions; titles sorted ignoring case; catalog not reordered", () -> {
            EventCatalogService c = catalog(new String[][]{
                {"A", "banana", "5"}, {"B", "Apple", "3"}, {"C", "cherry", "5"}, {"D", "apple pie", "3"}});
            Check.equal("[B, D, A, C]", ids(c.sortedEvents(SortField.CAPACITY, true)), "capacity asc");
            Check.equal("[A, C, B, D]", ids(c.sortedEvents(SortField.CAPACITY, false)), "capacity desc");
            Check.equal("[B, D, A, C]", ids(c.sortedEvents(SortField.TITLE, true)), "title asc");
            Check.equal("[C, A, D, B]", ids(c.sortedEvents(SortField.TITLE, false)), "title desc");
            Check.equal("[A, B, C, D]", ids(c.allEvents()), "catalog unchanged");
            return "capacity asc=" + ids(c.sortedEvents(SortField.CAPACITY, true)) + ", desc="
                    + ids(c.sortedEvents(SortField.CAPACITY, false)) + ", title asc="
                    + ids(c.sortedEvents(SortField.TITLE, true)) + "; catalog order still [A, B, C, D]";
        });
        t.test("SV-29", "Sort integration", "-", "Sort by available slots after reservations (cap 3 with 2 taken; cap 3 empty; cap 2 full)",
                "Ascending slots: E3 (0), E1 (1), E2 (3)", () -> {
            EventCatalogService c = catalog(new String[][]{{"E1", "One", "3"}, {"E2", "Two", "3"}, {"E3", "Three", "2"}});
            ReservationService rs = new ReservationService(c, () -> T0);
            for (int i = 1; i <= 2; i++) { rs.signIn("S" + i, "Student " + i); }
            rs.requestReservation("S1", "E1"); rs.requestReservation("S2", "E1");
            rs.requestReservation("S1", "E3"); rs.requestReservation("S2", "E3");
            Check.equal("[E3, E1, E2]", ids(c.sortedEvents(SortField.AVAILABLE_SLOTS, true)), "asc");
            Check.equal("[E2, E1, E3]", ids(c.sortedEvents(SortField.AVAILABLE_SLOTS, false)), "desc");
            return "ascending=" + ids(c.sortedEvents(SortField.AVAILABLE_SLOTS, true))
                    + ", descending=" + ids(c.sortedEvents(SortField.AVAILABLE_SLOTS, false));
        });
        t.test("SV-30", "Sort integration", "TC-13", "300 events with unique random dates: merge sort by date versus the tree's in-order traversal",
                "Both methods give the identical chronological order", () -> {
            Random rnd = new Random(13);
            List<Integer> offsets = new ArrayList<>();
            for (int i = 0; i < 300; i++) offsets.add(i);
            java.util.Collections.shuffle(offsets, rnd);
            EventCatalogService c = new EventCatalogService();
            for (int i = 0; i < 300; i++) {
                c.addEvent(String.format("E%03d", i), "Event " + i, "", T0.plusMinutes(offsets.get(i)), 5);
            }
            String viaSort = ids(c.sortedEvents(SortField.START_DATE, true));
            List<String> viaTree = new ArrayList<>();
            for (Event e : c.eventsChronological()) viaTree.add(e.getEventId());
            Check.equal(viaTree.toString(), viaSort, "orders");
            return "merge sort and BST in-order traversal agree on all 300 events";
        });
        t.test("SV-31", "Binary search integration", "TC-07", "Exact title lookup: duplicates, case, spaces, missing, blank; after update and remove; index reuse",
                "All equal titles found; misses return nothing; index rebuilt only after changes", () -> {
            EventCatalogService c = catalog(new String[][]{
                {"A", "Workshop", "5"}, {"B", "Seminar", "5"}, {"C", "workshop", "5"}, {"D", "Talk", "5"}});
            Check.equal("[A, C]", ids(c.findByExactTitle("  WORKSHOP ")), "duplicates, case, spaces");
            Check.equal("[B]", ids(c.findByExactTitle("Seminar")), "single");
            Check.equal(0, c.findByExactTitle("Sem").size(), "partial title is not an exact match");
            Check.equal(0, c.findByExactTitle("Zebra").size(), "after last");
            Check.equal(0, c.findByExactTitle("Aardvark").size(), "before first");
            Check.equal(0, c.findByExactTitle("").size(), "blank");
            Check.equal(0, c.findByExactTitle(null).size(), "null");
            Check.equal(1, c.titleIndexRebuilds(), "index built once for the lookups above");
            c.updateEventDetails("B", "Workshop", "", T0.plusDays(2));
            Check.equal("[A, B, C]", ids(c.findByExactTitle("workshop")), "after update");
            Check.equal(0, c.findByExactTitle("Seminar").size(), "old title gone");
            c.removeEvent("A");
            Check.equal("[B, C]", ids(c.findByExactTitle("workshop")), "after remove");
            Check.equal(3, c.titleIndexRebuilds(), "rebuilt once per change batch");
            Check.equal(0, c.checkConsistency().size(), "consistency");
            return "duplicates/case/spaces handled; misses empty; index rebuilds=" + c.titleIndexRebuilds() + " (only after changes)";
        });
        t.test("SV-32", "PrefixTree integration", "TC-07", "Autocomplete by title word; update a title; remove an event",
                "Matches any title word, ignoring case; follows updates and removals; blank gives nothing", () -> {
            EventCatalogService c = catalog(new String[][]{
                {"E1", "Intro to Data Structures Workshop", "5"},
                {"E2", "Data Science Basics Talk", "5"},
                {"E3", "Java Programming Bootcamp", "5"}});
            Check.equal("[E1, E2]", new TreeSet<>(idSet(c.suggestByTitlePrefix("DATA", 0))).toString(), "data");
            Check.equal("[E1]", idSet(c.suggestByTitlePrefix("struct", 0)).toString(), "mid-title word");
            Check.equal("[E3]", idSet(c.suggestByTitlePrefix("pro", 0)).toString(), "pro");
            Check.equal(1, c.suggestByTitlePrefix("data", 1).size(), "limit");
            Check.equal(0, c.suggestByTitlePrefix("   ", 0).size(), "blank");
            Check.equal(0, c.suggestByTitlePrefix("xyz", 0).size(), "no match");
            c.updateEventDetails("E2", "Machine Learning Talk", "", T0.plusDays(2));
            Check.equal("[E1]", idSet(c.suggestByTitlePrefix("data", 0)).toString(), "after update: old word gone");
            Check.equal("[E2]", idSet(c.suggestByTitlePrefix("mach", 0)).toString(), "after update: new word");
            c.removeEvent("E3");
            Check.equal(0, c.suggestByTitlePrefix("java", 0).size(), "after remove");
            Check.equal(0, c.checkConsistency().size(), "consistency");
            return "prefix 'DATA' -> E1,E2; 'struct' -> E1; after update 'data' -> E1 and 'mach' -> E2; removed event no longer suggested; tree nodes=" + c.trieNodes();
        });
        t.test("SV-33", "Algorithm cross-validation", "-", "300 random events with random titles; 150 random prefixes and 100 exact titles vs brute force; 80 random updates/removals, re-check",
                "Trie and binary search give exactly the same sets as linear scans, before and after changes; consistency passes", () -> {
            Random rnd = new Random(33);
            String[] vocab = {"data", "database", "java", "javascript", "python", "workshop", "seminar", "talk", "forum",
                    "summit", "career", "research", "writing", "design", "mobile", "cloud", "cyber", "security", "intro",
                    "advanced", "basics", "leadership", "student", "campus", "festival", "robotics", "ai", "web", "app", "lab"};
            EventCatalogService c = new EventCatalogService();
            for (int i = 0; i < 300; i++) {
                String title = vocab[rnd.nextInt(vocab.length)] + " " + vocab[rnd.nextInt(vocab.length)]
                        + (rnd.nextBoolean() ? " " + vocab[rnd.nextInt(vocab.length)] : "");
                c.addEvent(String.format("E%03d", i), title, "", T0.plusMinutes(i), 10);
            }
            verifySearches(c, rnd, vocab, 150, 100);
            int changes = 0;
            for (int i = 0; i < 80; i++) {
                String id = String.format("E%03d", rnd.nextInt(300));
                if (rnd.nextInt(3) == 0) {
                    if (c.removeEvent(id).isSuccess()) changes++;
                } else if (c.findById(id) != null) {
                    c.updateEventDetails(id, vocab[rnd.nextInt(vocab.length)] + " " + vocab[rnd.nextInt(vocab.length)],
                            "", T0.plusDays(2 + rnd.nextInt(50)));
                    changes++;
                }
            }
            verifySearches(c, rnd, vocab, 150, 100);
            Check.equal(0, c.checkConsistency().size(), "consistency");
            return "initial and post-change results matched brute force for 300 prefix and 200 exact-title queries; "
                    + changes + " changes applied; events left=" + c.eventCount() + ", trie nodes=" + c.trieNodes();
        });
        t.test("SV-35", "Binary search integration", "-", "Build the title index with a lookup, then ADD an event with that title, then look up again",
                "The new event is found (index is rebuilt after an add)", () -> {
            EventCatalogService c = catalog(new String[][]{{"A", "Workshop", "5"}});
            Check.equal("[A]", ids(c.findByExactTitle("workshop")), "first lookup builds the index");
            Check.isTrue(c.addEvent("B", "Workshop", "", T0.plusDays(9), 5).isSuccess(), "add");
            Check.equal("[A, B]", ids(c.findByExactTitle("workshop")), "after add");
            Check.isTrue(c.addEvent("C", "Another", "", T0.plusDays(10), 5).isSuccess(), "add other");
            Check.equal("[C]", ids(c.findByExactTitle("another")), "new title found");
            Check.equal(0, c.checkConsistency().size(), "consistency");
            return "index rebuilt after each add: second lookup returned [A, B]; 'another' returned [C]; rebuilds=" + c.titleIndexRebuilds();
        });
        t.test("SV-34", "Algorithm cross-validation", "-", "Change a title behind the service's back (direct setter), then run the consistency check",
                "The check reports the stale prefix-tree entry (proves the check can detect corruption)", () -> {
            EventCatalogService c = catalog(new String[][]{{"E1", "Original Title", "5"}});
            Check.equal(0, c.checkConsistency().size(), "clean first");
            c.findById("E1").setTitle("Different Words");
            DynamicArray<String> problems = c.checkConsistency();
            Check.isTrue(problems.size() > 0, "problem expected");
            return problems.size() + " problem(s) reported, first: " + problems.get(0);
        });
    }

    private static void verifySearches(EventCatalogService c, Random rnd, String[] vocab, int prefixes, int titles) {
        DynamicArray<Event> all = c.allEvents();
        for (int q = 0; q < prefixes; q++) {
            String word = vocab[rnd.nextInt(vocab.length)];
            String prefix = word.substring(0, 1 + rnd.nextInt(word.length()));
            Set<String> expected = new TreeSet<>();
            for (Event e : all) {
                for (String w : PrefixTree.tokenize(e.getTitle())) {
                    if (w.startsWith(prefix)) { expected.add(e.getEventId()); break; }
                }
            }
            Check.equal(expected.toString(), idSet(c.suggestByTitlePrefix(prefix, 0)).toString(), "prefix " + prefix);
        }
        Set<String> checkedTitles = new HashSet<>();
        for (int q = 0; q < titles; q++) {
            Event pick = all.get(rnd.nextInt(all.size()));
            String title = q % 2 == 0 ? pick.getTitle() : pick.getTitle().toUpperCase();
            checkedTitles.add(title);
            Set<String> expected = new TreeSet<>();
            for (Event e : all) if (e.getTitle().equalsIgnoreCase(title)) expected.add(e.getEventId());
            Check.equal(expected.toString(), idSet(c.findByExactTitle(title)).toString(), "title " + title);
        }
    }
}
