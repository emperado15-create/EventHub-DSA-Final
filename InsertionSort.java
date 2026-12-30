package eventhub.algo;

import eventhub.ds.DynamicArray;
import java.util.Comparator;

/**
 * Insertion sort, stable and in place. It is NOT used by the EventHub features; it exists as the
 * simple O(n^2) baseline that the benchmarks compare merge sort against.
 */
public final class InsertionSort {
    private InsertionSort() { }

    /** @return the number of comparisons made */
    public static <T> long sort(DynamicArray<T> array, Comparator<? super T> order) {
        if (array == null || order == null) {
            throw new IllegalArgumentException("Array and comparator are required.");
        }
        long comparisons = 0;
        for (int i = 1; i < array.size(); i++) {
            T item = array.get(i);
            int j = i - 1;
            while (j >= 0) {
                comparisons++;
                if (order.compare(array.get(j), item) <= 0) {   // equal items stay in order (stable)
                    break;
                }
                array.set(j + 1, array.get(j));
                j--;
            }
            array.set(j + 1, item);
        }
        return comparisons;
    }
}
