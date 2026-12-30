package eventhub.ds;

import java.util.function.BiConsumer;
import java.util.function.ToIntFunction;

/**
 * Custom hash table with separate chaining (used for event-ID lookup and the
 * active-reservation duplicate check). Does not use java.util.HashMap.
 * <ul>
 *   <li>Hash function: polynomial rolling hash with multiplier 31 over the characters of
 *       String.valueOf(key), sign bit cleared, then taken modulo the bucket count.</li>
 *   <li>Collisions: each bucket holds a chain; new entries are added at the head of the chain.</li>
 *   <li>Load factor = size / bucketCount. When an insertion pushes it above the limit,
 *       the bucket array is doubled and every entry is rehashed.</li>
 *   <li>get / remove of a missing key return null (explicit "not found"); null keys and values are rejected.</li>
 * </ul>
 * Average put/get/remove is O(1 + load factor); worst case O(n) when many keys share a bucket.
 */
public class ChainedHashTable<K, V> {
    public static final int DEFAULT_BUCKETS = 16;
    public static final double DEFAULT_LOAD_FACTOR_LIMIT = 0.75;
    private static final int MULTIPLIER = 31;

    private static class Entry<K, V> {
        final K key;
        V value;
        Entry<K, V> next;
        Entry(K key, V value, Entry<K, V> next) { this.key = key; this.value = value; this.next = next; }
    }

    private Entry<K, V>[] buckets;
    private int size;
    private int rehashCount;
    private final double loadFactorLimit;
    private final ToIntFunction<K> customHash; // null = default polynomial hash (only tests/benchmarks set this)

    public ChainedHashTable() {
        this(DEFAULT_BUCKETS, DEFAULT_LOAD_FACTOR_LIMIT, null);
    }

    public ChainedHashTable(int initialBuckets, double loadFactorLimit) {
        this(initialBuckets, loadFactorLimit, null);
    }

    /** The optional hash function lets tests force collisions deterministically. */
    @SuppressWarnings("unchecked")
    public ChainedHashTable(int initialBuckets, double loadFactorLimit, ToIntFunction<K> customHash) {
        if (initialBuckets < 1) {
            throw new IllegalArgumentException("Bucket count must be at least 1.");
        }
        if (loadFactorLimit <= 0) {
            throw new IllegalArgumentException("Load-factor limit must be positive.");
        }
        this.buckets = (Entry<K, V>[]) new Entry[initialBuckets];
        this.loadFactorLimit = loadFactorLimit;
        this.customHash = customHash;
    }

    /** Inserts or updates. Returns the previous value if the key existed, otherwise null. */
    public V put(K key, V value) {
        requireNonNull(key, value);
        int index = indexFor(key, buckets.length);
        for (Entry<K, V> e = buckets[index]; e != null; e = e.next) {
            if (e.key.equals(key)) {
                V old = e.value;
                e.value = value;
                return old;
            }
        }
        buckets[index] = new Entry<>(key, value, buckets[index]);
        size++;
        if (loadFactor() > loadFactorLimit) {
            rehash();
        }
        return null;
    }

    /** Returns the value for the key, or null if the key is not stored. */
    public V get(K key) {
        if (key == null) {
            return null;
        }
        for (Entry<K, V> e = buckets[indexFor(key, buckets.length)]; e != null; e = e.next) {
            if (e.key.equals(key)) {
                return e.value;
            }
        }
        return null;
    }

    public boolean containsKey(K key) {
        return get(key) != null;
    }

    /** Removes the key and returns its value, or null if the key was not stored. */
    public V remove(K key) {
        if (key == null) {
            return null;
        }
        int index = indexFor(key, buckets.length);
        Entry<K, V> prev = null;
        for (Entry<K, V> e = buckets[index]; e != null; prev = e, e = e.next) {
            if (e.key.equals(key)) {
                if (prev == null) {
                    buckets[index] = e.next;
                } else {
                    prev.next = e.next;
                }
                size--;
                return e.value;
            }
        }
        return null;
    }

    /** Visits every stored key/value pair (bucket order, not insertion order). */
    public void forEach(BiConsumer<K, V> action) {
        for (Entry<K, V> head : buckets) {
            for (Entry<K, V> e = head; e != null; e = e.next) {
                action.accept(e.key, e.value);
            }
        }
    }

    public void clear() {
        for (int i = 0; i < buckets.length; i++) {
            buckets[i] = null;
        }
        size = 0;
    }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
    public int bucketCount() { return buckets.length; }
    public double loadFactor() { return (double) size / buckets.length; }
    public double loadFactorLimit() { return loadFactorLimit; }
    public int rehashCount() { return rehashCount; }

    /** Length of the longest chain (a measure of how badly keys collide). O(b + n). */
    public int maxChainLength() {
        int max = 0;
        for (Entry<K, V> head : buckets) {
            int len = 0;
            for (Entry<K, V> e = head; e != null; e = e.next) {
                len++;
            }
            max = Math.max(max, len);
        }
        return max;
    }

    /** Doubles the bucket array and re-inserts every entry at its new position. O(b + n). */
    @SuppressWarnings("unchecked")
    private void rehash() {
        Entry<K, V>[] old = buckets;
        Entry<K, V>[] bigger = (Entry<K, V>[]) new Entry[old.length * 2];
        for (Entry<K, V> head : old) {
            Entry<K, V> e = head;
            while (e != null) {
                Entry<K, V> next = e.next; // save before relinking
                int index = indexFor(e.key, bigger.length);
                e.next = bigger[index];
                bigger[index] = e;
                e = next;
            }
        }
        buckets = bigger;
        rehashCount++;
    }

    private int hash(K key) {
        if (customHash != null) {
            return customHash.applyAsInt(key) & Integer.MAX_VALUE;
        }
        String s = String.valueOf(key);
        int h = 0;
        for (int i = 0; i < s.length(); i++) {
            h = MULTIPLIER * h + s.charAt(i);
        }
        return h & Integer.MAX_VALUE; // clear the sign bit so the index is never negative
    }

    private int indexFor(K key, int bucketCount) {
        return hash(key) % bucketCount;
    }

    private void requireNonNull(K key, V value) {
        if (key == null || value == null) {
            throw new IllegalArgumentException("Null keys and values are not allowed.");
        }
    }
}
