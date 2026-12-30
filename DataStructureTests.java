package eventhub.test;

import eventhub.ds.*;
import eventhub.model.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Unit tests for the six custom data structures and the model validation. */
public final class DataStructureTests {
    private DataStructureTests() { }

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 20, 9, 0);

    private static Event ev(String id, LocalDateTime start) {
        return new Event(id, "Event " + id, "", start, 10);
    }

    private static String ids(List<Event> list) {
        List<String> out = new ArrayList<>();
        for (Event e : list) out.add(e.getEventId());
        return out.toString();
    }

    public static void register(TestRunner t) {
        arrayTests(t);
        listTests(t);
        stackTests(t);
        queueTests(t);
        hashTests(t);
        treeTests(t);
        modelTests(t);
    }

    // ---------------------------------------------------------------- DynamicArray
    private static void arrayTests(TestRunner t) {
        t.test("DS-01", "DynamicArray", "TC-10", "Add 100 items to an array with initial capacity 4",
                "size 100; capacity grows by doubling to 128; 5 resizes; every item still readable", () -> {
            DynamicArray<Integer> a = new DynamicArray<>();
            for (int i = 0; i < 100; i++) a.add(i);
            Check.equal(100, a.size(), "size");
            Check.equal(128, a.capacity(), "capacity");
            Check.equal(5, a.resizeCount(), "resizeCount");
            for (int i = 0; i < 100; i++) Check.equal(i, a.get(i), "get(" + i + ")");
            return "size=" + a.size() + ", capacity=" + a.capacity() + ", resizes=" + a.resizeCount()
                    + ", get(0)=" + a.get(0) + ", get(99)=" + a.get(99);
        });
        t.test("DS-02", "DynamicArray", "TC-10", "Add exactly 4 items to capacity 4, then add a fifth",
                "No resize at exactly full; resize happens on the 5th add (capacity 4 -> 8)", () -> {
            DynamicArray<String> a = new DynamicArray<>(4);
            for (int i = 0; i < 4; i++) a.add("x" + i);
            Check.equal(0, a.resizeCount(), "resizes when full");
            Check.equal(4, a.capacity(), "capacity when full");
            a.add("x4");
            Check.equal(1, a.resizeCount(), "resizes after 5th");
            Check.equal(8, a.capacity(), "capacity after 5th");
            return "after 4 adds: capacity=4, resizes=0; after 5th: capacity=" + a.capacity() + ", resizes=" + a.resizeCount();
        });
        t.test("DS-03", "DynamicArray", "-", "Remove the middle item of [A,B,C,D,E]",
                "Later items shift left: [A,B,D,E], size 4, removed item is C", () -> {
            DynamicArray<String> a = new DynamicArray<>();
            for (String s : new String[]{"A", "B", "C", "D", "E"}) a.add(s);
            Check.equal("C", a.removeAt(2), "removed");
            Check.equal(4, a.size(), "size");
            String result = a.get(0) + a.get(1) + a.get(2) + a.get(3);
            Check.equal("ABDE", result, "contents");
            return "removed=C, contents=" + result + ", size=" + a.size();
        });
        t.test("DS-04", "DynamicArray", "-", "Remove first and last items; set an item; read first/middle/last",
                "First/last removal works; set returns the old value and replaces it", () -> {
            DynamicArray<Integer> a = new DynamicArray<>();
            for (int i = 1; i <= 5; i++) a.add(i);
            Check.equal(1, a.removeAt(0), "remove first");
            Check.equal(5, a.removeAt(a.size() - 1), "remove last");
            Check.equal(3, a.size(), "size");
            Check.equal(3, a.set(1, 30), "set returns old");
            Check.equal(30, a.get(1), "replaced");
            return "after removals size=3; set(1,30) returned 3; get(1)=30; first=" + a.get(0) + ", last=" + a.get(2);
        });
        t.test("DS-05", "DynamicArray", "-", "get(-1), get(size), removeAt on empty array, constructor capacity 0",
                "IndexOutOfBoundsException for bad indexes; IllegalArgumentException for capacity 0", () -> {
            DynamicArray<Integer> a = new DynamicArray<>();
            Check.throwsException(IndexOutOfBoundsException.class, () -> a.get(-1), "get(-1)");
            Check.throwsException(IndexOutOfBoundsException.class, () -> a.get(0), "get on empty");
            Check.throwsException(IndexOutOfBoundsException.class, () -> a.removeAt(0), "removeAt on empty");
            Check.throwsException(IllegalArgumentException.class, () -> new DynamicArray<Integer>(0), "capacity 0");
            return "all four invalid operations were rejected with the expected exception";
        });
        t.test("DS-06", "DynamicArray", "TC-07", "findFirst / indexOf for an existing and a missing value",
                "Existing value found; missing value returns null / -1", () -> {
            DynamicArray<String> a = new DynamicArray<>();
            a.add("alpha"); a.add("beta");
            Check.equal("beta", a.findFirst(s -> s.equals("beta")), "found");
            Check.equal(null, a.findFirst(s -> s.equals("zzz")), "missing");
            Check.equal(1, a.indexOf(s -> s.equals("beta")), "indexOf found");
            Check.equal(-1, a.indexOf(s -> s.equals("zzz")), "indexOf missing");
            return "found beta at index 1; missing value returned null and -1";
        });
    }

    // ---------------------------------------------------------------- SinglyLinkedList
    private static void listTests(TestRunner t) {
        t.test("DS-07", "SinglyLinkedList", "-", "addFirst(1), addFirst(2), addFirst(3); then addLast(0)",
                "Traversal order is 3,2,1,0 (head insertion puts newest first)", () -> {
            SinglyLinkedList<Integer> l = new SinglyLinkedList<>();
            l.addFirst(1); l.addFirst(2); l.addFirst(3); l.addLast(0);
            String s = join(l);
            Check.equal("3,2,1,0", s, "order");
            Check.equal(4, l.size(), "size");
            return "order=" + s + ", size=" + l.size();
        });
        t.test("DS-08", "SinglyLinkedList", "-", "insertAt head, middle, and tail of [B,C]",
                "Results in [A,B,X,C,D] after inserting A at 0, X at 2, D at the end", () -> {
            SinglyLinkedList<String> l = new SinglyLinkedList<>();
            l.addLast("B"); l.addLast("C");
            l.insertAt(0, "A");
            l.insertAt(2, "X");
            l.insertAt(l.size(), "D");
            String s = join(l);
            Check.equal("A,B,X,C,D", s, "order");
            return "order=" + s;
        });
        t.test("DS-09", "SinglyLinkedList", "-", "removeAt head, middle, tail, and removeFirstMatch from [A,B,C,D,E]",
                "Removing index 0, index 2 of the remainder, and last leaves valid links", () -> {
            SinglyLinkedList<String> l = new SinglyLinkedList<>();
            for (String s : new String[]{"A", "B", "C", "D", "E"}) l.addLast(s);
            Check.equal("A", l.removeAt(0), "head");
            Check.equal("D", l.removeAt(2), "middle");   // [B,C,D,E] -> index 2 = D
            Check.equal("E", l.removeAt(l.size() - 1), "tail");
            Check.equal("B,C", join(l), "remaining");
            Check.isTrue(l.removeFirstMatch(s -> s.equals("C")), "removeFirstMatch existing");
            Check.isTrue(!l.removeFirstMatch(s -> s.equals("Z")), "removeFirstMatch missing");
            Check.equal("B", join(l), "after match removal");
            return "removed A (head), D (middle), E (tail), C (by match); remaining=" + join(l) + ", size=" + l.size();
        });
        t.test("DS-10", "SinglyLinkedList", "TC-07", "findFirst for first, last, and missing items",
                "First and last found by traversal; missing returns null", () -> {
            SinglyLinkedList<Integer> l = new SinglyLinkedList<>();
            for (int i = 1; i <= 5; i++) l.addLast(i);
            Check.equal(1, l.findFirst(x -> x == 1), "first");
            Check.equal(5, l.findFirst(x -> x == 5), "last");
            Check.equal(null, l.findFirst(x -> x == 99), "missing");
            return "found 1 (first) and 5 (last); 99 returned null";
        });
        t.test("DS-11", "SinglyLinkedList", "TC-11", "Operations on an empty list; invalid indexes",
                "Empty traversal does nothing; removal/find return false/null; bad indexes throw", () -> {
            SinglyLinkedList<Integer> l = new SinglyLinkedList<>();
            int[] visited = {0};
            l.forEach(x -> visited[0]++);
            Check.equal(0, visited[0], "visited");
            Check.equal(null, l.findFirst(x -> true), "find on empty");
            Check.isTrue(!l.removeFirstMatch(x -> true), "remove on empty");
            Check.throwsException(IndexOutOfBoundsException.class, () -> l.removeAt(0), "removeAt empty");
            Check.throwsException(IndexOutOfBoundsException.class, () -> l.get(0), "get empty");
            Check.throwsException(IndexOutOfBoundsException.class, () -> l.insertAt(1, 5), "insertAt beyond size");
            Check.throwsException(IndexOutOfBoundsException.class, () -> l.insertAt(-1, 5), "insertAt negative");
            return "empty list handled without failure; invalid indexes rejected";
        });
        t.test("DS-12", "SinglyLinkedList", "-", "Remove the only item, then add again",
                "List becomes empty (size 0) and accepts new items", () -> {
            SinglyLinkedList<String> l = new SinglyLinkedList<>();
            l.addFirst("only");
            l.removeAt(0);
            Check.isTrue(l.isEmpty(), "empty after removal");
            l.addFirst("again");
            Check.equal("again", l.get(0), "re-add");
            return "size after removal=0; after re-add size=" + l.size();
        });
    }

    // ---------------------------------------------------------------- ArrayStack
    private static void stackTests(TestRunner t) {
        t.test("DS-13", "ArrayStack", "TC-12", "push 1,2,3 then pop three times",
                "Items come out in reverse order 3,2,1 (LIFO)", () -> {
            ArrayStack<Integer> s = new ArrayStack<>();
            s.push(1); s.push(2); s.push(3);
            Check.equal(3, s.peek(), "peek");
            Check.equal(3, s.size(), "size unchanged by peek");
            String out = s.pop() + "," + s.pop() + "," + s.pop();
            Check.equal("3,2,1", out, "pop order");
            Check.isTrue(s.isEmpty(), "empty");
            return "pop order=" + out + ", empty=" + s.isEmpty();
        });
        t.test("DS-14", "ArrayStack", "TC-11", "pop() and peek() on an empty stack",
                "Both return null; stack stays usable", () -> {
            ArrayStack<String> s = new ArrayStack<>();
            Check.equal(null, s.pop(), "pop empty");
            Check.equal(null, s.peek(), "peek empty");
            s.push("ok");
            Check.equal("ok", s.peek(), "usable after");
            return "pop=null, peek=null on empty; push/peek works afterwards";
        });
        t.test("DS-15", "ArrayStack", "-", "Push 1000 items (more than the initial capacity of 8)",
                "Stack grows; all items popped in reverse order", () -> {
            ArrayStack<Integer> s = new ArrayStack<>();
            for (int i = 0; i < 1000; i++) s.push(i);
            Check.equal(1000, s.size(), "size");
            for (int i = 999; i >= 0; i--) Check.equal(i, s.pop(), "pop " + i);
            return "1000 pushes and 1000 pops in correct LIFO order";
        });
        t.test("DS-16", "ArrayStack", "TC-12", "Iterate over [10,20,30] pushed in that order",
                "Iteration is newest first: 30,20,10", () -> {
            ArrayStack<Integer> s = new ArrayStack<>();
            s.push(10); s.push(20); s.push(30);
            List<Integer> seen = new ArrayList<>();
            for (int x : s) seen.add(x);
            Check.equal("[30, 20, 10]", seen.toString(), "iteration");
            Check.throwsException(IllegalArgumentException.class, () -> s.push(null), "null push");
            return "iteration=" + seen + "; null push rejected";
        });
    }

    // ---------------------------------------------------------------- LinkedQueue
    private static void queueTests(TestRunner t) {
        t.test("DS-17", "LinkedQueue", "TC-06", "enqueue A,B,C then dequeue three times",
                "Items leave in arrival order A,B,C (FIFO)", () -> {
            LinkedQueue<String> q = new LinkedQueue<>();
            q.enqueue("A"); q.enqueue("B"); q.enqueue("C");
            Check.equal("A", q.peek(), "peek");
            String out = q.dequeue() + q.dequeue() + q.dequeue();
            Check.equal("ABC", out, "order");
            return "dequeue order=" + out;
        });
        t.test("DS-18", "LinkedQueue", "TC-11", "dequeue() and peek() on an empty queue",
                "Both return null without failure", () -> {
            LinkedQueue<String> q = new LinkedQueue<>();
            Check.equal(null, q.dequeue(), "dequeue empty");
            Check.equal(null, q.peek(), "peek empty");
            Check.isTrue(q.isEmpty(), "empty");
            return "dequeue=null, peek=null, isEmpty=true";
        });
        t.test("DS-19", "LinkedQueue", "TC-11", "Enqueue one item, dequeue it, then enqueue again",
                "Rear reference is reset when the queue empties; new item is retrievable", () -> {
            LinkedQueue<Integer> q = new LinkedQueue<>();
            q.enqueue(1);
            Check.equal(1, q.dequeue(), "first");
            q.enqueue(2);
            q.enqueue(3);
            Check.equal(2, q.dequeue(), "second");
            Check.equal(3, q.dequeue(), "third");
            Check.equal(0, q.size(), "size");
            return "after emptying, re-enqueue 2,3 produced 2 then 3; size=0";
        });
        t.test("DS-20", "LinkedQueue", "TC-21", "contains / findFirst on [A,B,C]; iterate front to rear; null enqueue",
                "Predicate search works without removing; iteration is oldest first; null rejected", () -> {
            LinkedQueue<String> q = new LinkedQueue<>();
            q.enqueue("A"); q.enqueue("B"); q.enqueue("C");
            Check.isTrue(q.contains(s -> s.equals("B")), "contains B");
            Check.isTrue(!q.contains(s -> s.equals("Z")), "not contains Z");
            Check.equal("B", q.findFirst(s -> s.equals("B")), "findFirst");
            StringBuilder sb = new StringBuilder();
            for (String s : q) sb.append(s);
            Check.equal("ABC", sb.toString(), "iteration");
            Check.equal(3, q.size(), "size unchanged");
            Check.throwsException(IllegalArgumentException.class, () -> q.enqueue(null), "null enqueue");
            return "contains B=true, Z=false; iteration=ABC; size still 3; null rejected";
        });
    }

    // ---------------------------------------------------------------- ChainedHashTable
    private static void hashTests(TestRunner t) {
        t.test("DS-21", "ChainedHashTable", "TC-14", "put/get 5 keys; put an existing key with a new value",
                "Values retrievable; update replaces the value and does not increase size", () -> {
            ChainedHashTable<String, Integer> h = new ChainedHashTable<>();
            for (int i = 0; i < 5; i++) h.put("key" + i, i);
            Check.equal(2, h.get("key2"), "get");
            Check.equal(2, h.put("key2", 99), "put returns old");
            Check.equal(99, h.get("key2"), "updated");
            Check.equal(5, h.size(), "size");
            return "get(key2)=2, after update=99, size=" + h.size();
        });
        t.test("DS-22", "ChainedHashTable", "TC-14", "Insert 6 keys that all hash to the same bucket (forced hash function), 16 buckets",
                "All six keys share one chain (max chain length 6) and remain retrievable", () -> {
            ChainedHashTable<String, Integer> h = new ChainedHashTable<>(16, 100.0, k -> 7);
            for (int i = 0; i < 6; i++) h.put("k" + i, i);
            Check.equal(6, h.maxChainLength(), "chain");
            for (int i = 0; i < 6; i++) Check.equal(i, h.get("k" + i), "get k" + i);
            return "maxChainLength=" + h.maxChainLength() + ", all 6 keys retrievable";
        });
        t.test("DS-23", "ChainedHashTable", "TC-14", "Remove head, middle, and tail of a 4-key collision chain",
                "Each removal unlinks correctly; other keys remain retrievable", () -> {
            ChainedHashTable<String, Integer> h = new ChainedHashTable<>(16, 100.0, k -> 3);
            for (int i = 0; i < 4; i++) h.put("k" + i, i); // chain order (head first): k3,k2,k1,k0
            Check.equal(3, h.remove("k3"), "head");
            Check.equal(1, h.remove("k1"), "middle");
            Check.equal(0, h.remove("k0"), "tail");
            Check.equal(2, h.get("k2"), "remaining");
            Check.equal(1, h.size(), "size");
            return "removed k3 (head), k1 (middle), k0 (tail); k2 still found; size=1";
        });
        t.test("DS-24", "ChainedHashTable", "TC-15", "Insert 13 keys into 16 buckets with limit 0.75",
                "Rehash happens when load exceeds 0.75 (13th insert): 32 buckets, 1 rehash, all keys retrievable, load factor drops", () -> {
            ChainedHashTable<String, Integer> h = new ChainedHashTable<>(16, 0.75);
            for (int i = 0; i < 12; i++) h.put("key" + i, i);
            Check.equal(16, h.bucketCount(), "buckets after 12");
            Check.equal(0, h.rehashCount(), "rehashes after 12");
            double before = h.loadFactor();
            h.put("key12", 12);
            Check.equal(32, h.bucketCount(), "buckets after 13");
            Check.equal(1, h.rehashCount(), "rehashes after 13");
            Check.isTrue(h.loadFactor() < before, "load factor decreased");
            for (int i = 0; i < 13; i++) Check.equal(i, h.get("key" + i), "get key" + i);
            return String.format("buckets 16 -> %d, rehashes=%d, load factor %.4f -> %.4f, all 13 keys retrievable",
                    h.bucketCount(), h.rehashCount(), before, h.loadFactor());
        });
        t.test("DS-25", "ChainedHashTable", "TC-15", "Insert 5,000 keys starting from 16 buckets",
                "Repeated rehashing keeps load factor <= 0.75; every key retrievable; size 5000", () -> {
            ChainedHashTable<String, Integer> h = new ChainedHashTable<>();
            for (int i = 0; i < 5000; i++) h.put("S" + i + "|E" + (i % 50), i);
            Check.equal(5000, h.size(), "size");
            Check.isTrue(h.loadFactor() <= 0.75, "load factor " + h.loadFactor());
            for (int i = 0; i < 5000; i++) Check.equal(i, h.get("S" + i + "|E" + (i % 50)), "get " + i);
            return String.format("size=5000, buckets=%d, rehashes=%d, load factor=%.4f, max chain=%d",
                    h.bucketCount(), h.rehashCount(), h.loadFactor(), h.maxChainLength());
        });
        t.test("DS-26", "ChainedHashTable", "TC-16", "get/remove of a key that is not stored; null key",
                "Explicit not-found (null); table unchanged; null key rejected by put", () -> {
            ChainedHashTable<String, Integer> h = new ChainedHashTable<>();
            h.put("a", 1);
            Check.equal(null, h.get("missing"), "get missing");
            Check.equal(null, h.remove("missing"), "remove missing");
            Check.equal(null, h.get(null), "get null");
            Check.equal(1, h.size(), "size unchanged");
            Check.throwsException(IllegalArgumentException.class, () -> h.put(null, 5), "null key");
            Check.throwsException(IllegalArgumentException.class, () -> h.put("b", null), "null value");
            return "get/remove of missing key returned null; size still 1; null key/value rejected";
        });
        t.test("DS-27", "ChainedHashTable", "TC-17", "Composite key: put, remove, put again",
                "After removal the key is absent; re-inserting works (re-reserve after cancellation)", () -> {
            ChainedHashTable<String, String> h = new ChainedHashTable<>();
            String key = "2026-0001" + "|" + "EV-01";
            h.put(key, "R1");
            Check.isTrue(h.containsKey(key), "present");
            h.remove(key);
            Check.isTrue(!h.containsKey(key), "absent after remove");
            h.put(key, "R2");
            Check.equal("R2", h.get(key), "re-inserted");
            return "key present -> removed -> absent -> re-inserted with new value R2";
        });
        t.test("DS-28", "ChainedHashTable", "-", "Hash function: negative hash codes and a custom hasher returning a negative number",
                "Bucket index is never negative (sign bit cleared)", () -> {
            ChainedHashTable<String, Integer> h = new ChainedHashTable<>(16, 100.0, k -> Integer.MIN_VALUE);
            h.put("neg", 1);
            Check.equal(1, h.get("neg"), "retrievable");
            ChainedHashTable<String, Integer> d = new ChainedHashTable<>();
            for (int i = 0; i < 200; i++) d.put("a-long-identifier-" + i + "-zzzzzzzzzzzz", i);
            for (int i = 0; i < 200; i++) Check.equal(i, d.get("a-long-identifier-" + i + "-zzzzzzzzzzzz"), "long key " + i);
            return "keys with negative/overflowing hash values stored and retrieved without errors";
        });
    }

    // ---------------------------------------------------------------- EventBST
    private static void treeTests(TestRunner t) {
        t.test("DS-29", "EventBST", "TC-13", "Insert events with start times in mixed order",
                "In-order traversal lists them chronologically", () -> {
            EventBST bst = new EventBST();
            String[] order = {"E3", "E1", "E5", "E2", "E4"};
            int[] day = {3, 1, 5, 2, 4};
            for (int i = 0; i < order.length; i++) {
                Event e = ev(order[i], T0.plusDays(day[i]));
                bst.insert(e.key(), e);
            }
            String r = ids(bst.inOrder());
            Check.equal("[E1, E2, E3, E4, E5]", r, "order");
            Check.equal(5, bst.size(), "size");
            return "in-order=" + r + ", size=" + bst.size() + ", height=" + bst.height();
        });
        t.test("DS-30", "EventBST", "TC-13", "Three events with the identical start time but different IDs",
                "Event ID is the tie-breaker: order is A, B, C; no duplicate key", () -> {
            EventBST bst = new EventBST();
            for (String id : new String[]{"C", "A", "B"}) {
                Event e = ev(id, T0);
                Check.isTrue(bst.insert(e.key(), e), "insert " + id);
            }
            String r = ids(bst.inOrder());
            Check.equal("[A, B, C]", r, "tie-break order");
            return "in-order=" + r;
        });
        t.test("DS-31", "EventBST", "TC-13", "Insert the same key twice",
                "Second insert is rejected (returns false); tree unchanged", () -> {
            EventBST bst = new EventBST();
            Event e = ev("E1", T0);
            Check.isTrue(bst.insert(e.key(), e), "first");
            Check.isTrue(!bst.insert(e.key(), e), "duplicate");
            Check.equal(1, bst.size(), "size");
            return "first insert true, duplicate insert false, size=" + bst.size();
        });
        t.test("DS-32", "EventBST", "TC-18", "Insert 2,000 events in ascending date order (skewed tree)",
                "Traversal still correct and chronological; height equals n (2000); no crash", () -> {
            EventBST bst = new EventBST();
            for (int i = 0; i < 2000; i++) {
                Event e = ev("E" + String.format("%04d", i), T0.plusMinutes(i));
                bst.insert(e.key(), e);
            }
            List<Event> out = bst.inOrder();
            Check.equal(2000, out.size(), "size");
            for (int i = 0; i < 2000; i++) {
                Check.equal("E" + String.format("%04d", i), out.get(i).getEventId(), "position " + i);
            }
            Check.equal(2000, bst.height(), "height");
            return "2000 ascending inserts: in-order correct, height=" + bst.height() + " (equals n, i.e. fully skewed)";
        });
        t.test("DS-33", "EventBST", "TC-19", "Delete a leaf, a node with one child, and a node with two children",
                "Remaining keys stay in order; deleted events no longer listed or found", () -> {
            EventBST bst = new EventBST();
            // Shape: root 4; left 2 (children 1,3); right 6 (left child 5 only)
            int[] days = {4, 2, 6, 1, 3, 5};
            for (int d : days) {
                Event e = ev("E" + d, T0.plusDays(d));
                bst.insert(e.key(), e);
            }
            Check.isTrue(bst.delete(ev("E1", T0.plusDays(1)).key()), "delete leaf");
            Check.isTrue(bst.delete(ev("E6", T0.plusDays(6)).key()), "delete one-child node");
            Check.isTrue(bst.delete(ev("E2", T0.plusDays(2)).key()), "delete node (now one child: 3)");
            // Rebuild a two-child case on a fresh tree:
            EventBST two = new EventBST();
            for (int d : new int[]{4, 2, 6, 1, 3, 5, 7}) {
                Event e = ev("E" + d, T0.plusDays(d));
                two.insert(e.key(), e);
            }
            Check.isTrue(two.delete(ev("E4", T0.plusDays(4)).key()), "delete root with two children");
            Check.equal("[E1, E2, E3, E5, E6, E7]", ids(two.inOrder()), "order after two-child delete");
            Check.equal(null, two.search(ev("E4", T0.plusDays(4)).key()), "deleted not found");
            Check.equal(3, bst.size(), "first tree size");
            return "leaf, one-child, and two-child deletions done; tree A in-order=" + ids(bst.inOrder())
                    + ", tree B in-order=" + ids(two.inOrder());
        });
        t.test("DS-34", "EventBST", "TC-19", "Delete a key that does not exist; search for existing and missing keys",
                "delete returns false and changes nothing; search finds existing, returns null for missing", () -> {
            EventBST bst = new EventBST();
            Event e = ev("E1", T0);
            bst.insert(e.key(), e);
            Check.isTrue(!bst.delete(ev("NOPE", T0.plusDays(9)).key()), "delete missing");
            Check.equal(1, bst.size(), "size");
            Check.equal("E1", bst.search(e.key()).getEventId(), "search found");
            Check.equal(null, bst.search(ev("NOPE", T0.plusDays(9)).key()), "search missing");
            return "delete(missing)=false, size=1, search(existing)=E1, search(missing)=null";
        });
        t.test("DS-35", "EventBST", "TC-20", "Traverse, search, delete, and measure height of an empty tree",
                "Empty list, null, false, and height 0; no error", () -> {
            EventBST bst = new EventBST();
            Check.equal(0, bst.inOrder().size(), "inOrder");
            Check.equal(null, bst.search(ev("X", T0).key()), "search");
            Check.isTrue(!bst.delete(ev("X", T0).key()), "delete");
            Check.equal(0, bst.height(), "height");
            Check.isTrue(bst.isEmpty(), "isEmpty");
            return "inOrder size=0, search=null, delete=false, height=0";
        });
        t.test("DS-36", "EventBST", "TC-13", "Random-order insert of 1,000 events, then delete every second one",
                "In-order stays sorted throughout; size matches", () -> {
            EventBST bst = new EventBST();
            java.util.Random rnd = new java.util.Random(42);
            List<Integer> nums = new ArrayList<>();
            for (int i = 0; i < 1000; i++) nums.add(i);
            java.util.Collections.shuffle(nums, rnd);
            for (int n : nums) {
                Event e = ev("E" + String.format("%04d", n), T0.plusMinutes(n));
                bst.insert(e.key(), e);
            }
            for (int n = 0; n < 1000; n += 2) {
                Check.isTrue(bst.delete(ev("E" + String.format("%04d", n), T0.plusMinutes(n)).key()), "delete " + n);
            }
            List<Event> out = bst.inOrder();
            Check.equal(500, out.size(), "size");
            for (int i = 0; i < out.size(); i++) {
                Check.equal("E" + String.format("%04d", 2 * i + 1), out.get(i).getEventId(), "pos " + i);
            }
            return "seeded random inserts (seed 42) of 1000, deleted 500; remaining 500 are in correct order; height=" + bst.height();
        });
    }

    // ---------------------------------------------------------------- Model validation
    private static void modelTests(TestRunner t) {
        t.test("MD-01", "Model validation", "TC-02", "Event with blank ID, ID containing '|', blank title, capacity 0, null date",
                "Each invalid event is rejected with IllegalArgumentException", () -> {
            Check.throwsException(IllegalArgumentException.class, () -> new Event("", "T", "", T0, 5), "blank id");
            Check.throwsException(IllegalArgumentException.class, () -> new Event("A|B", "T", "", T0, 5), "pipe id");
            Check.throwsException(IllegalArgumentException.class, () -> new Event("E1", "  ", "", T0, 5), "blank title");
            Check.throwsException(IllegalArgumentException.class, () -> new Event("E1", "T", "", T0, 0), "zero capacity");
            Check.throwsException(IllegalArgumentException.class, () -> new Event("E1", "T", "", null, 5), "null date");
            return "5 invalid events rejected";
        });
        t.test("MD-02", "Model validation", "TC-02", "Student with blank ID or blank name; valid student with padded text",
                "Invalid rejected; valid student trimmed", () -> {
            Check.throwsException(IllegalArgumentException.class, () -> new Student("", "Ana"), "blank id");
            Check.throwsException(IllegalArgumentException.class, () -> new Student("S1", ""), "blank name");
            Student s = new Student("  2026-0001 ", "  Ana Cruz ");
            Check.equal("2026-0001", s.studentId(), "id trimmed");
            Check.equal("Ana Cruz", s.name(), "name trimmed");
            return "blank values rejected; '  2026-0001 ' stored as '" + s.studentId() + "'";
        });
        t.test("MD-03", "Model validation", "TC-22", "Event capacity 3, activeReservationCount raised to 5 (as when capacity is lowered)",
                "availableSlots never negative; decrement below zero is rejected", () -> {
            Event e = new Event("E1", "T", "", T0, 5);
            for (int i = 0; i < 5; i++) e.incrementActive();
            e.setCapacity(3);
            Check.equal(0, e.availableSlots(), "available");
            Event f = new Event("E2", "T", "", T0, 5);
            Check.throwsException(IllegalStateException.class, f::decrementActive, "decrement at zero");
            return "capacity 3 with 5 active -> availableSlots=0; decrement at 0 rejected";
        });
        t.test("MD-04", "Model validation", "-", "EventKey ordering with equal times and different IDs",
                "Compared by date-time first, then event ID", () -> {
            EventKey a = new EventKey(T0, "A");
            EventKey b = new EventKey(T0, "B");
            EventKey later = new EventKey(T0.plusHours(1), "A");
            Check.isTrue(a.compareTo(b) < 0, "A<B");
            Check.isTrue(b.compareTo(later) < 0, "earlier time first");
            Check.equal(0, a.compareTo(new EventKey(T0, "A")), "equal");
            return "A<B at same time; earlier time sorts first; identical keys compare equal";
        });
    }

    private static String join(Iterable<?> items) {
        StringBuilder sb = new StringBuilder();
        for (Object o : items) {
            if (sb.length() > 0) sb.append(',');
            sb.append(o);
        }
        return sb.toString();
    }
}
