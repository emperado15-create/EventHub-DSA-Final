# Final Term algorithms: facts taken from the implemented code

All three are implemented from scratch in `eventhub.algo` and operate on the custom `DynamicArray`.
Reference sorts/scans from `java.util` are used only inside tests to check answers.
**Instructor approval of this set: confirm and record it here before submission.**

## Merge sort (sorting, divide and conquer) - `MergeSort`
- Used by: `EventCatalogService.sortedEvents(field, ascending)` (sort by title, start date, capacity, available slots)
  and to build the title index that binary search uses.
- Data and ordering rule: events; the comparator depends on the chosen field; descending uses the reversed comparator.
- Divide: split [lo..hi] at the middle. Solve: sort each half recursively. Stop: range of 0 or 1 items.
  Combine: merge through a buffer, taking the LEFT item when items are equal.
- Stable: yes (equal items keep their catalog order, in both directions).
- Shortcut implemented: if the last item of the left half <= the first of the right half, the merge is skipped.
- Time: O(n log n) comparisons in the average and worst case; O(n) comparisons on already sorted input (measured exactly n-1).
- Space: O(n) buffer; recursion depth about log2(n); not in place.
- Measured in tests: 1,024 sorted -> 1,023 comparisons; 4,096 random -> under the n*ceil(log2 n) bound of 49,152. Timing comparison with insertion sort: BENCHMARK_REPORT.md section 3.7.
- Why chosen over alternatives: guaranteed O(n log n) and stable (quick sort is not stable and has an O(n^2) worst case;
  heap sort is not stable; insertion/bubble sort are O(n^2)). `InsertionSort` exists ONLY as a benchmark baseline.
- Limitation: needs extra memory; sorting a snapshot costs O(n log n) each time unless the result is cached
  (the title index is cached until the next change).

## Binary search (searching) - `BinarySearch`
- Used by: `EventCatalogService.findByExactTitle(title)` on the title-sorted index.
- Condition: the array must be sorted by the same ordering as the comparison function (case-insensitive title).
- Duplicates: returns the leftmost match; the caller then walks forward over equal titles.
- Missing key / empty array: returns -1 (`lowerBound` returns the insertion point).
- Time: O(log n) comparisons (measured worst case 18 for 100,000 items); space O(1) (iterative).
- Cost of the precondition: the index is rebuilt (merge sort, O(n log n)) lazily after any add/update/remove and reused until the next change.
- Linear search (`DynamicArray.findFirst/indexOf`, `EventCatalogService.search`) remains for substring/ID search where order does not help.

## Prefix tree / trie (advanced technique) - `PrefixTree`
- Used by: `EventCatalogService.suggestByTitlePrefix(prefix, limit)` (title autocomplete).
- What is stored: every distinct word of every event title (lower-cased; words split at non-letter/digit characters);
  the node where a word ends holds the events containing that word.
- Character rules: any character is allowed (not limited to a-z); case-insensitive; surrounding spaces trimmed.
- Layout: first-child / next-sibling lists kept sorted by character -> memory proportional to stored characters,
  and results come out in alphabetical word order.
- Operations: insert, exact `contains`, `remove` (with pruning of useless nodes), `findByPrefix(prefix, limit)` (DFS below the prefix node, results de-duplicated).
- Time: insert and exact lookup O(L*s) on average (the "already stored?" check is a hash table, see the performance note below); remove O(L*s + k) for k events sharing the word; prefix query O(P*s) + O(m) for the m nodes/values below the prefix, with an optional result limit.
- Space: O(total stored characters) in the worst case; shared prefixes are stored once.
- Kept in sync with the catalog on every add, title update, and remove; `checkConsistency()` verifies it.
- Why chosen: prefix queries are the core of autocomplete; a scan of all titles is O(n * title length) per keystroke,
  while the tree walks only the prefix and the matching subtree.
- Performance note: the first version scanned a list to avoid duplicates and building for 50,000 events took 13.7 s (benchmark B9, `benchmark-results/B9-before-fix.csv`); with the hash-table check it takes 0.18 s. See BENCHMARK_REPORT.md 3.9.1.
- Limitation: stores words, not arbitrary substrings ("ware" will not match "Software"); the linear `search` handles substrings.
