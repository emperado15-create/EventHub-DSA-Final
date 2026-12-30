package eventhub.algo;

import eventhub.ds.DynamicArray;
import java.util.function.ToIntBiFunction;

/**
 * Binary search on a custom {@link DynamicArray} that is already sorted by the same ordering used by
 * the comparison function. The comparison function returns a negative number, zero or a positive number
 * when the element sorts before, equal to or after the key.
 * <ul>
 *   <li>Requires sorted input; on unsorted input the result is not meaningful.</li>
 *   <li>Duplicates: the LEFTMOST matching index is returned.</li>
 *   <li>Missing key or empty array: -1 (or the insertion point from {@link #lowerBound}).</li>
 *   <li>Time O(log n) comparisons, space O(1) (iterative).</li>
 * </ul>
 */
public final class BinarySearch {
    private BinarySearch() { }

    /** Index of the first element that is not smaller than the key (array size if every element is smaller). */
    public static <T, K> int lowerBound(DynamicArray<T> sorted, K key, ToIntBiFunction<T, K> compareToKey) {
        int low = 0;
        int high = sorted.size();           // search the half-open range [low, high)
        while (low < high) {
            int mid = low + (high - low) / 2;
            if (compareToKey.applyAsInt(sorted.get(mid), key) < 0) {
                low = mid + 1;              // element is before the key: discard the left half
            } else {
                high = mid;                 // element is at or after the key: keep it as a candidate
            }
        }
        return low;
    }

    /** Index of the leftmost element equal to the key, or -1 if there is none. */
    public static <T, K> int firstIndexOf(DynamicArray<T> sorted, K key, ToIntBiFunction<T, K> compareToKey) {
        int index = lowerBound(sorted, key, compareToKey);
        if (index < sorted.size() && compareToKey.applyAsInt(sorted.get(index), key) == 0) {
            return index;
        }
        return -1;
    }
}
