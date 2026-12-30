package eventhub.algo;

import eventhub.ds.ChainedHashTable;
import eventhub.ds.DynamicArray;
import eventhub.ds.SinglyLinkedList;
import java.util.Locale;
import java.util.function.Function;

/**
 * Prefix tree (trie) used for event-title autocomplete. Every word of an event title is stored
 * character by character; the node reached at the end of a word holds the events that contain
 * that word. A prefix query walks to the prefix node and collects every event below it.
 * <ul>
 *   <li><b>Character rules:</b> words are lower-cased (Locale.ROOT). Any character is allowed, so the tree is not
 *       limited to a fixed alphabet. Titles are split into words at every character that is not a letter or digit.</li>
 *   <li><b>Node layout:</b> first-child / next-sibling lists kept in character order. Memory is proportional to
 *       the characters actually stored (no 26- or 128-slot arrays), and results come out in alphabetical word order.</li>
 *   <li><b>Time:</b> insert and exact lookup O(L * s) on average for a word of L characters and s distinct sibling
 *       characters per node (the "already stored?" check uses a hash table); remove O(L * s + k) where k events share the word;
 *       a prefix query is O(P * s) to reach the prefix node plus O(m) to collect the m nodes and values below it.</li>
 *   <li><b>Space:</b> O(total stored characters) nodes in the worst case, less when words share prefixes.</li>
 *   <li>Removing an event deletes nodes that no longer lead to any word (pruning).</li>
 * </ul>
 *
 * @param <V> the stored value type (Event); an identity function is supplied so that one value found under
 *            several words is reported only once
 */
public class PrefixTree<V> {
    private static class Node<V> {
        final char ch;
        Node<V> firstChild;
        Node<V> nextSibling;
        SinglyLinkedList<V> values;                  // non-null only where a word ends; keeps insertion order (newest first)
        ChainedHashTable<String, Boolean> members;   // identities stored in values, for O(1) "already stored?" checks
        Node(char ch) { this.ch = ch; }
    }

    private final Node<V> root = new Node<>('\0');
    private final Function<V, String> identity;
    private int nodeCount;      // nodes excluding the root
    private int wordCount;      // distinct words stored
    private int entryCount;     // (word, value) pairs stored

    public PrefixTree(Function<V, String> identity) {
        this.identity = identity;
    }

    /** Lower-cased distinct words of a text, split at every character that is not a letter or digit. */
    public static DynamicArray<String> tokenize(String text) {
        DynamicArray<String> words = new DynamicArray<>();
        if (text == null) {
            return words;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder current = new StringBuilder();
        for (int i = 0; i <= lower.length(); i++) {
            char c = i < lower.length() ? lower.charAt(i) : ' ';
            if (Character.isLetterOrDigit(c)) {
                current.append(c);
            } else if (current.length() > 0) {
                String word = current.toString();
                current.setLength(0);
                if (words.indexOf(w -> w.equals(word)) < 0) {
                    words.add(word);
                }
            }
        }
        return words;
    }

    /** Stores the value under the word. Storing the same (word, value) pair twice has no effect. */
    public void insert(String word, V value) {
        String w = normalize(word);
        if (w.isEmpty() || value == null) {
            throw new IllegalArgumentException("A word and a value are required.");
        }
        Node<V> current = root;
        for (int i = 0; i < w.length(); i++) {
            current = childOrCreate(current, w.charAt(i));
        }
        if (current.values == null) {
            current.values = new SinglyLinkedList<>();
            current.members = new ChainedHashTable<>();
            wordCount++;
        }
        // The hash table answers "is this value already stored under the word?" in O(1) on average. (An earlier
        // version scanned the value list instead; the benchmarks showed that this made building the tree quadratic
        // for common words shared by thousands of events.)
        if (current.members.put(identity.apply(value), Boolean.TRUE) == null) {
            current.values.addFirst(value);
            entryCount++;
        }
    }

    /** True if the value is stored under exactly this word. */
    public boolean contains(String word, V value) {
        Node<V> node = find(normalize(word));
        if (node == null || node.values == null || value == null) {
            return false;
        }
        return node.members.containsKey(identity.apply(value));
    }

    /** Removes the value from the word and prunes nodes that no longer lead anywhere. */
    public boolean remove(String word, V value) {
        String w = normalize(word);
        if (w.isEmpty() || value == null) {
            return false;
        }
        boolean[] removed = {false};
        remove(root, w, 0, identity.apply(value), removed);
        return removed[0];
    }

    /** Returns true if the node can be deleted from its parent. */
    private boolean remove(Node<V> node, String w, int depth, String id, boolean[] removed) {
        if (depth == w.length()) {                         // base case: reached the end of the word
            if (node.values == null || node.members.remove(id) == null) {
                return false;
            }
            node.values.removeFirstMatch(v -> identity.apply(v).equals(id));   // O(k) for k values sharing this word
            removed[0] = true;
            entryCount--;
            if (node.values.isEmpty()) {
                node.values = null;
                node.members = null;
                wordCount--;
            }
            return node.values == null && node.firstChild == null;
        }
        char c = w.charAt(depth);
        Node<V> prev = null;
        Node<V> child = node.firstChild;
        while (child != null && child.ch < c) {
            prev = child;
            child = child.nextSibling;
        }
        if (child == null || child.ch != c) {              // base case: word not in the tree
            return false;
        }
        if (remove(child, w, depth + 1, id, removed)) {    // child became useless: unlink it
            if (prev == null) {
                node.firstChild = child.nextSibling;
            } else {
                prev.nextSibling = child.nextSibling;
            }
            nodeCount--;
            return node.values == null && node.firstChild == null;
        }
        return false;
    }

    /**
     * Distinct values stored under any word that starts with the prefix, in alphabetical word order.
     * An empty prefix matches everything. {@code limit <= 0} means no limit.
     */
    public DynamicArray<V> findByPrefix(String prefix, int limit) {
        DynamicArray<V> out = new DynamicArray<>();
        Node<V> start = find(normalize(prefix));
        if (start != null) {
            collect(start, out, new ChainedHashTable<String, Boolean>(), limit);
        }
        return out;
    }

    /** Depth-first collection; returns true when the limit has been reached and the search should stop. */
    private boolean collect(Node<V> node, DynamicArray<V> out, ChainedHashTable<String, Boolean> seen, int limit) {
        if (node.values != null) {
            for (V v : node.values) {
                if (seen.put(identity.apply(v), Boolean.TRUE) == null) {
                    out.add(v);
                    if (limit > 0 && out.size() >= limit) {
                        return true;
                    }
                }
            }
        }
        for (Node<V> child = node.firstChild; child != null; child = child.nextSibling) {
            if (collect(child, out, seen, limit)) {
                return true;
            }
        }
        return false;
    }

    private Node<V> find(String w) {
        Node<V> current = root;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            Node<V> child = current.firstChild;
            while (child != null && child.ch < c) {
                child = child.nextSibling;
            }
            if (child == null || child.ch != c) {
                return null;
            }
            current = child;
        }
        return current;
    }

    private Node<V> childOrCreate(Node<V> parent, char c) {
        Node<V> prev = null;
        Node<V> child = parent.firstChild;
        while (child != null && child.ch < c) {
            prev = child;
            child = child.nextSibling;
        }
        if (child != null && child.ch == c) {
            return child;
        }
        Node<V> created = new Node<>(c);
        created.nextSibling = child;
        if (prev == null) {
            parent.firstChild = created;
        } else {
            prev.nextSibling = created;
        }
        nodeCount++;
        return created;
    }

    private static String normalize(String word) {
        return word == null ? "" : word.trim().toLowerCase(Locale.ROOT);
    }

    public int nodeCount() { return nodeCount; }
    public int wordCount() { return wordCount; }
    public int entryCount() { return entryCount; }
    public boolean isEmpty() { return entryCount == 0; }
}
