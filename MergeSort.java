package eventhub.algo;

import eventhub.ds.DynamicArray;
import java.util.Comparator;

/**
 * Merge sort (divide and conquer) on a custom {@link DynamicArray}.
 * <ul>
 *   <li><b>Divide:</b> split the range [lo..hi] at the middle.</li>
 *   <li><b>Solve:</b> sort each half recursively. <b>Stop condition:</b> a range of 0 or 1 items is already sorted.</li>
 *   <li><b>Combine:</b> merge the two sorted halves through a buffer. When items compare equal the
 *       item from the LEFT half is taken first, which makes the sort <b>stable</b>.</li>
 * </ul>
 * Shortcut: if the last item of the left half is not greater than the first item of the right half
 * the halves are already in order and the merge is skipped, so an already sorted array needs only
 * about n-1 comparisons.
 * <p>Time O(n log n) in the best-of-merge, average and worst cases (O(n) comparisons when already sorted);
 * extra space O(n) for the buffer; recursion depth about log2(n). Not in place.</p>
 */
public final class MergeSort {
    private MergeSort() { }

    /**
     * Sorts the array in place with the given ordering.
     *
     * @return the number of comparisons made (used by tests and benchmarks)
     */
    public static <T> long sort(DynamicArray<T> array, Comparator<? super T> order) {
        if (array == null || order == null) {
            throw new IllegalArgumentException("Array and comparator are required.");
        }
        int n = array.size();
        if (n < 2) {
            return 0;
        }
        Object[] buffer = new Object[n];
        long[] comparisons = {0};
        sort(array, buffer, 0, n - 1, order, comparisons);
        return comparisons[0];
    }

    private static <T> void sort(DynamicArray<T> a, Object[] buffer, int lo, int hi,
                                 Comparator<? super T> order, long[] comparisons) {
        if (lo >= hi) {                       // base case: 0 or 1 item
            return;
        }
        int mid = lo + (hi - lo) / 2;
        sort(a, buffer, lo, mid, order, comparisons);        // sort left half
        sort(a, buffer, mid + 1, hi, order, comparisons);    // sort right half
        comparisons[0]++;
        if (order.compare(a.get(mid), a.get(mid + 1)) <= 0) { // halves already in order
            return;
        }
        merge(a, buffer, lo, mid, hi, order, comparisons);
    }

    @SuppressWarnings("unchecked")
    private static <T> void merge(DynamicArray<T> a, Object[] buffer, int lo, int mid, int hi,
                                  Comparator<? super T> order, long[] comparisons) {
        for (int i = lo; i <= hi; i++) {      // copy the range into the buffer
            buffer[i] = a.get(i);
        }
        int left = lo;
        int right = mid + 1;
        int k = lo;
        while (left <= mid && right <= hi) {
            comparisons[0]++;
            if (order.compare((T) buffer[left], (T) buffer[right]) <= 0) {   // <= keeps equal items in order (stable)
                a.set(k++, (T) buffer[left++]);
            } else {
                a.set(k++, (T) buffer[right++]);
            }
        }
        while (left <= mid) {                 // leftovers of the left half
            a.set(k++, (T) buffer[left++]);
        }
        while (right <= hi) {                 // leftovers of the right half
            a.set(k++, (T) buffer[right++]);
        }
    }
}
