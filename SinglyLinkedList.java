package eventhub.ds;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Custom singly linked list (used for reservation records).
 * Only a head reference is kept, so adding at the head is O(1) while
 * adding at the tail, searching, and positional access are O(n).
 */
public class SinglyLinkedList<T> implements Iterable<T> {
    private static class Node<T> {
        T item;
        Node<T> next;
        Node(T item, Node<T> next) { this.item = item; this.next = next; }
    }

    private Node<T> head;
    private int size;

    /** O(1). */
    public void addFirst(T item) {
        head = new Node<>(item, head);
        size++;
    }

    /** O(n): walks to the last node. */
    public void addLast(T item) {
        insertAt(size, item);
    }

    /** Inserts so that the new item ends up at the given index (0..size). O(index). */
    public void insertAt(int index, T item) {
        if (index < 0 || index > size) {
            throw new IndexOutOfBoundsException("Index " + index + " is outside 0.." + size + ".");
        }
        if (index == 0) {
            addFirst(item);
            return;
        }
        Node<T> prev = head;
        for (int i = 0; i < index - 1; i++) {
            prev = prev.next;
        }
        prev.next = new Node<>(item, prev.next);
        size++;
    }

    /** Removes and returns the item at index. O(index). */
    public T removeAt(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Index " + index + " is outside 0.." + (size - 1) + ".");
        }
        Node<T> removed;
        if (index == 0) {
            removed = head;
            head = head.next;
        } else {
            Node<T> prev = head;
            for (int i = 0; i < index - 1; i++) {
                prev = prev.next;
            }
            removed = prev.next;
            prev.next = removed.next;
        }
        size--;
        return removed.item;
    }

    /** Removes the first item matching the predicate; returns true if one was removed. O(n). */
    public boolean removeFirstMatch(Predicate<T> predicate) {
        Node<T> prev = null;
        for (Node<T> cur = head; cur != null; prev = cur, cur = cur.next) {
            if (predicate.test(cur.item)) {
                if (prev == null) {
                    head = cur.next;
                } else {
                    prev.next = cur.next;
                }
                size--;
                return true;
            }
        }
        return false;
    }

    /** Traverses from the head; returns the first match or null. O(n), O(1) extra space. */
    public T findFirst(Predicate<T> predicate) {
        for (Node<T> cur = head; cur != null; cur = cur.next) {
            if (predicate.test(cur.item)) {
                return cur.item;
            }
        }
        return null;
    }

    public T get(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Index " + index + " is outside 0.." + (size - 1) + ".");
        }
        Node<T> cur = head;
        for (int i = 0; i < index; i++) {
            cur = cur.next;
        }
        return cur.item;
    }

    public void forEach(Consumer<? super T> action) {
        for (Node<T> cur = head; cur != null; cur = cur.next) {
            action.accept(cur.item);
        }
    }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }

    public void clear() {
        head = null;
        size = 0;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<T>() {
            private Node<T> cur = head;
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
