package eventhub.ds;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.function.Predicate;

/**
 * Custom linked queue (FIFO) used for each event's waiting list.
 * Front and rear references make enqueue, dequeue, and peek O(1).
 * dequeue() and peek() on an empty queue return null; null items are rejected.
 * Iteration goes from the front (oldest) to the rear (newest) without removing items.
 */
public class LinkedQueue<T> implements Iterable<T> {
    private static class Node<T> {
        final T item;
        Node<T> next;
        Node(T item) { this.item = item; }
    }

    private Node<T> front;
    private Node<T> rear;
    private int size;

    public void enqueue(T item) {
        if (item == null) {
            throw new IllegalArgumentException("Null items cannot be enqueued.");
        }
        Node<T> node = new Node<>(item);
        if (rear == null) {
            front = node;
        } else {
            rear.next = node;
        }
        rear = node;
        size++;
    }

    /** Removes and returns the front item, or null when empty. */
    public T dequeue() {
        if (front == null) {
            return null;
        }
        T item = front.item;
        front = front.next;
        if (front == null) {
            rear = null; // queue became empty: reset the rear too
        }
        size--;
        return item;
    }

    /** Returns the front item without removing it, or null when empty. */
    public T peek() {
        return front == null ? null : front.item;
    }

    /** True if any queued item matches (O(n)). */
    public boolean contains(Predicate<T> predicate) {
        for (Node<T> cur = front; cur != null; cur = cur.next) {
            if (predicate.test(cur.item)) {
                return true;
            }
        }
        return false;
    }

    /** First matching item from the front, or null (O(n)). */
    public T findFirst(Predicate<T> predicate) {
        for (Node<T> cur = front; cur != null; cur = cur.next) {
            if (predicate.test(cur.item)) {
                return cur.item;
            }
        }
        return null;
    }

    public boolean isEmpty() { return size == 0; }
    public int size() { return size; }

    public void clear() {
        front = null;
        rear = null;
        size = 0;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<T>() {
            private Node<T> cur = front;
            @Override public boolean hasNext() { return cur != null; }
            @Override public T next() {
                if (cur == null) throw new NoSuchElementException();
                T item = cur.item;
                cur = cur.next;
                return item;
            }
        };
    }
}
