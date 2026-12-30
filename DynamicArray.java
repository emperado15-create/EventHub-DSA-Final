package eventhub.ds;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.function.Predicate;

/**
 * Custom resizable array (used for the event catalog).
 * <p>Keeps a backing array whose length is the <b>capacity</b> and a separate
 * <b>size</b> (number of stored items). When size reaches capacity, a new array of
 * twice the capacity is allocated and the items are copied (the "resize").
 * Does not use java.util.ArrayList.</p>
 * <ul>
 *   <li>get / set: O(1)</li>
 *   <li>add: amortized O(1); a single add that triggers a resize is O(n)</li>
 *   <li>removeAt: O(n) because later items are shifted left</li>
 * </ul>
 */
public class DynamicArray<T> implements Iterable<T> {
    public static final int DEFAULT_CAPACITY = 4;
    public static final int GROWTH_FACTOR = 2;

    private Object[] data;
    private int size;
    private int resizeCount;

    public DynamicArray() { this(DEFAULT_CAPACITY); }

    public DynamicArray(int initialCapacity) {
        if (initialCapacity < 1) {
            throw new IllegalArgumentException("Initial capacity must be at least 1.");
        }
        data = new Object[initialCapacity];
    }

    /** Appends an item at the end, growing the backing array first if it is full. */
    public void add(T item) {
        if (size == data.length) {
            resize();
        }
        data[size++] = item;
    }

    @SuppressWarnings("unchecked")
    public T get(int index) {
        checkIndex(index);
        return (T) data[index];
    }

    /** Replaces the item at index and returns the previous item. */
    @SuppressWarnings("unchecked")
    public T set(int index, T item) {
        checkIndex(index);
        T old = (T) data[index];
        data[index] = item;
        return old;
    }

    /** Removes and returns the item at index, shifting later items one position left. */
    @SuppressWarnings("unchecked")
    public T removeAt(int index) {
        checkIndex(index);
        T removed = (T) data[index];
        for (int i = index; i < size - 1; i++) {
            data[i] = data[i + 1];
        }
        data[--size] = null;
        return removed;
    }

    /** Linear search: first item matching the predicate, or null if none (O(n)). */
    @SuppressWarnings("unchecked")
    public T findFirst(Predicate<T> predicate) {
        for (int i = 0; i < size; i++) {
            if (predicate.test((T) data[i])) {
                return (T) data[i];
            }
        }
        return null;
    }

    /** Index of the first matching item, or -1 (O(n)). */
    @SuppressWarnings("unchecked")
    public int indexOf(Predicate<T> predicate) {
        for (int i = 0; i < size; i++) {
            if (predicate.test((T) data[i])) {
                return i;
            }
        }
        return -1;
    }

    public void clear() {
        for (int i = 0; i < size; i++) {
            data[i] = null;
        }
        size = 0;
    }

    public int size() { return size; }
    public int capacity() { return data.length; }
    public boolean isEmpty() { return size == 0; }
    /** Number of times the backing array has been enlarged (shown in the monitor and benchmarks). */
    public int resizeCount() { return resizeCount; }

    private void resize() {
        int newCapacity = Math.max(1, data.length * GROWTH_FACTOR);
        Object[] bigger = new Object[newCapacity];
        for (int i = 0; i < size; i++) {
            bigger[i] = data[i];
        }
        data = bigger;
        resizeCount++;
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Index " + index + " is outside 0.." + (size - 1) + ".");
        }
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<T>() {
            private int next = 0;
            @Override public boolean hasNext() { return next < size; }
            @SuppressWarnings("unchecked")
            @Override public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                return (T) data[next++];
            }
        };
    }
}
