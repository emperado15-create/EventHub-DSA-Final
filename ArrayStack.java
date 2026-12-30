package eventhub.ds;

import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Custom array-based stack (LIFO) used for the recent reservation-action history.
 * A direct top index makes push, pop, and peek O(1) (push is amortized O(1) when
 * the backing array doubles). pop() and peek() on an empty stack return null
 * instead of failing, and null items are rejected so null always means "empty".
 * Iteration goes from the newest item to the oldest.
 */
public class ArrayStack<T> implements Iterable<T> {
    private static final int INITIAL_CAPACITY = 8;

    private Object[] data = new Object[INITIAL_CAPACITY];
    private int top; // index of the next free slot == current size

    public void push(T item) {
        if (item == null) {
            throw new IllegalArgumentException("Null items cannot be pushed.");
        }
        if (top == data.length) {
            Object[] bigger = new Object[data.length * 2];
            for (int i = 0; i < top; i++) {
                bigger[i] = data[i];
            }
            data = bigger;
        }
        data[top++] = item;
    }

    /** Removes and returns the newest item, or null when empty. */
    @SuppressWarnings("unchecked")
    public T pop() {
        if (top == 0) {
            return null;
        }
        T item = (T) data[--top];
        data[top] = null;
        return item;
    }

    /** Returns the newest item without removing it, or null when empty. */
    @SuppressWarnings("unchecked")
    public T peek() {
        return top == 0 ? null : (T) data[top - 1];
    }

    public boolean isEmpty() { return top == 0; }
    public int size() { return top; }

    public void clear() {
        for (int i = 0; i < top; i++) {
            data[i] = null;
        }
        top = 0;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<T>() {
            private int next = top - 1;
            @Override public boolean hasNext() { return next >= 0; }
            @SuppressWarnings("unchecked")
            @Override public T next() {
                if (next < 0) throw new NoSuchElementException();
                return (T) data[next--];
            }
        };
    }
}
