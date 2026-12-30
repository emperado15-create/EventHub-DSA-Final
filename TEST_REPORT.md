# EventHub — Test Report

Every row below is read from `test-results/results.csv` (unit, service, algorithm and persistence tests) and `test-results/gui-results.csv` (GUI smoke tests), which the test programs write themselves each time they run. The *Actual result* column is produced by the test code from the values it really observed.

**Total: 124 tests — 124 passed, 0 failed.**  (Unit/service/algorithm/persistence: 112; GUI: 12.)

## 1. How the tests were run

* Environment: OpenJDK 21 on a single-core Linux virtual machine (see `benchmark-results/environment.txt`).
* Commands: `java -cp out eventhub.test.AllTests` (unit/service/algorithm/persistence) and `java -cp out eventhub.test.GuiTestsMain` (GUI). Both exit with a non-zero code if any test fails.
* **No external test framework** is used; `TestRunner` and `Check` are small classes in `eventhub.test`.
* **GUI tests** build the real Swing screens (`AppRoot`, tables, buttons, `EventFormPanel`), press the real buttons and read the real tables. Pop-up dialogs are replaced by a recording stand-in (`GuiTestsMain.Recorder`) so tests never block, and every message the user would have seen is checked. The screens are lightweight Swing components, so the tests also run on a computer without a display.
* **What the GUI tests do NOT cover:** the two thin window wrappers `MainFrame` (a `JFrame`) and `EventFormDialog` (a `JDialog`), the real `JOptionPane` pop-ups, visual appearance, and mouse/keyboard focus behaviour. The sandbox used for development has a headless Java runtime that cannot open windows, so **the real application window was never opened during development here**. It must be started once on the Windows computer (`run.bat`) as a final manual check.
* Reference results such as `java.util` sorting or brute-force scans are used **only inside tests** to check answers; the system itself uses the custom implementations.

## 2. Results by area

| Area | Passed | Failed |
|---|---|---|
| Actions stack | 2 | 0 |
| Algorithm cross-validation | 2 | 0 |
| ArrayStack | 4 | 0 |
| Binary search integration | 2 | 0 |
| BinarySearch | 5 | 0 |
| Capacity | 2 | 0 |
| Catalog | 6 | 0 |
| ChainedHashTable | 8 | 0 |
| DynamicArray | 6 | 0 |
| EventBST | 8 | 0 |
| GUI | 12 | 0 |
| InsertionSort (baseline) | 2 | 0 |
| LinkedQueue | 4 | 0 |
| MergeSort | 8 | 0 |
| Model validation | 4 | 0 |
| Persistence | 12 | 0 |
| PrefixTree | 9 | 0 |
| PrefixTree integration | 1 | 0 |
| Reservation | 10 | 0 |
| Result flags | 1 | 0 |
| Sample data | 1 | 0 |
| SinglyLinkedList | 6 | 0 |
| Sort integration | 3 | 0 |
| Students | 1 | 0 |
| Waiting list | 5 | 0 |

## 3. Test-quality check: mutation testing (performed manually during development)

To check that the tests can actually detect faults, bugs were deliberately introduced into a **copy** of the code ("mutants") and the tests were re-run. The mutation scripts were typed ad hoc and are **not** included in the repository; the table records what was done and what was found.

| Test group | Mutants tried | Caught by the tests | Notes |
|---|---|---|---|
| Data structures | 3 | 3 | queue rear not reset, hash table never rehashes, tree delete broken |
| Services and persistence | 14 | 13 | The one that "survived" changed nothing (my mutation was a no-op), so it was discarded. 13 valid mutants, all caught. |
| Algorithms and integration | 13 | 12 (after 2 new tests) | 10 were caught at first. Two survivors exposed **real test gaps** (insertion-sort stability; index refresh after adding an event). Tests AL-24 and SV-35 were added and both mutants were then caught. The 13th mutant is *equivalent* (it removes a redundant copy loop and cannot change behaviour). |
| GUI | 8 | 8 (after 1 new test) | One survivor (form closing after a rejected save) exposed a gap; test GUI-11 was added. |

These counts come from the development session's logs, not from a script in the repository. One test, written for a persistence check, was found to be vacuous (it could never fail) and was replaced.

## 4. Defects found by testing and benchmarking

| Found by | Defect | Fix |
|---|---|---|
| Benchmark B9 | Prefix-tree build time grew far faster than linearly (13.7 s for 50,000 events) because of a list scan for duplicates | Hash-table membership check; build now 0.18 s (see `BENCHMARK_REPORT.md` 3.9.1) |
| Design review while adding persistence tests | Unreadable saved data would be overwritten by the next successful save | Unreadable files are copied to a `backup-…` folder before anything else (tests PS-10, PS-11) |
| Design review | Sample-data generator could overwrite existing data | Refuses unless `--force` is given (test PS-12) |
| Vacuity review | A persistence test assertion could never fail | Replaced with a real check |

## 5. Manuscript test plan coverage

The manuscript's planned test cases TC-01 … TC-25 are mapped through the *Related manuscript test* column below. TC-24 (regression) and TC-25 (pilot benchmark) are covered by re-running the whole suite and by the benchmark programs, not by single tests. TC-12 (integration) is covered at service level (SV-09) and GUI level (GUI tests); a full manual walk-through in the real window is still recommended.

## 6. Complete test list

| ID | Area | Related manuscript test | Input | Expected | Actual result | Status |
|---|---|---|---|---|---|---|
| DS-01 | DynamicArray | TC-10 | Add 100 items to an array with initial capacity 4 | size 100; capacity grows by doubling to 128; 5 resizes; every item still readable | size=100, capacity=128, resizes=5, get(0)=0, get(99)=99 | PASS |
| DS-02 | DynamicArray | TC-10 | Add exactly 4 items to capacity 4, then add a fifth | No resize at exactly full; resize happens on the 5th add (capacity 4 -> 8) | after 4 adds: capacity=4, resizes=0; after 5th: capacity=8, resizes=1 | PASS |
| DS-03 | DynamicArray | - | Remove the middle item of [A,B,C,D,E] | Later items shift left: [A,B,D,E], size 4, removed item is C | removed=C, contents=ABDE, size=4 | PASS |
| DS-04 | DynamicArray | - | Remove first and last items; set an item; read first/middle/last | First/last removal works; set returns the old value and replaces it | after removals size=3; set(1,30) returned 3; get(1)=30; first=2, last=4 | PASS |
| DS-05 | DynamicArray | - | get(-1), get(size), removeAt on empty array, constructor capacity 0 | IndexOutOfBoundsException for bad indexes; IllegalArgumentException for capacity 0 | all four invalid operations were rejected with the expected exception | PASS |
| DS-06 | DynamicArray | TC-07 | findFirst / indexOf for an existing and a missing value | Existing value found; missing value returns null / -1 | found beta at index 1; missing value returned null and -1 | PASS |
| DS-07 | SinglyLinkedList | - | addFirst(1), addFirst(2), addFirst(3); then addLast(0) | Traversal order is 3,2,1,0 (head insertion puts newest first) | order=3,2,1,0, size=4 | PASS |
| DS-08 | SinglyLinkedList | - | insertAt head, middle, and tail of [B,C] | Results in [A,B,X,C,D] after inserting A at 0, X at 2, D at the end | order=A,B,X,C,D | PASS |
| DS-09 | SinglyLinkedList | - | removeAt head, middle, tail, and removeFirstMatch from [A,B,C,D,E] | Removing index 0, index 2 of the remainder, and last leaves valid links | removed A (head), D (middle), E (tail), C (by match); remaining=B, size=1 | PASS |
| DS-10 | SinglyLinkedList | TC-07 | findFirst for first, last, and missing items | First and last found by traversal; missing returns null | found 1 (first) and 5 (last); 99 returned null | PASS |
| DS-11 | SinglyLinkedList | TC-11 | Operations on an empty list; invalid indexes | Empty traversal does nothing; removal/find return false/null; bad indexes throw | empty list handled without failure; invalid indexes rejected | PASS |
| DS-12 | SinglyLinkedList | - | Remove the only item, then add again | List becomes empty (size 0) and accepts new items | size after removal=0; after re-add size=1 | PASS |
| DS-13 | ArrayStack | TC-12 | push 1,2,3 then pop three times | Items come out in reverse order 3,2,1 (LIFO) | pop order=3,2,1, empty=true | PASS |
| DS-14 | ArrayStack | TC-11 | pop() and peek() on an empty stack | Both return null; stack stays usable | pop=null, peek=null on empty; push/peek works afterwards | PASS |
| DS-15 | ArrayStack | - | Push 1000 items (more than the initial capacity of 8) | Stack grows; all items popped in reverse order | 1000 pushes and 1000 pops in correct LIFO order | PASS |
| DS-16 | ArrayStack | TC-12 | Iterate over [10,20,30] pushed in that order | Iteration is newest first: 30,20,10 | iteration=[30, 20, 10]; null push rejected | PASS |
| DS-17 | LinkedQueue | TC-06 | enqueue A,B,C then dequeue three times | Items leave in arrival order A,B,C (FIFO) | dequeue order=ABC | PASS |
| DS-18 | LinkedQueue | TC-11 | dequeue() and peek() on an empty queue | Both return null without failure | dequeue=null, peek=null, isEmpty=true | PASS |
| DS-19 | LinkedQueue | TC-11 | Enqueue one item, dequeue it, then enqueue again | Rear reference is reset when the queue empties; new item is retrievable | after emptying, re-enqueue 2,3 produced 2 then 3; size=0 | PASS |
| DS-20 | LinkedQueue | TC-21 | contains / findFirst on [A,B,C]; iterate front to rear; null enqueue | Predicate search works without removing; iteration is oldest first; null rejected | contains B=true, Z=false; iteration=ABC; size still 3; null rejected | PASS |
| DS-21 | ChainedHashTable | TC-14 | put/get 5 keys; put an existing key with a new value | Values retrievable; update replaces the value and does not increase size | get(key2)=2, after update=99, size=5 | PASS |
| DS-22 | ChainedHashTable | TC-14 | Insert 6 keys that all hash to the same bucket (forced hash function), 16 buckets | All six keys share one chain (max chain length 6) and remain retrievable | maxChainLength=6, all 6 keys retrievable | PASS |
| DS-23 | ChainedHashTable | TC-14 | Remove head, middle, and tail of a 4-key collision chain | Each removal unlinks correctly; other keys remain retrievable | removed k3 (head), k1 (middle), k0 (tail); k2 still found; size=1 | PASS |
| DS-24 | ChainedHashTable | TC-15 | Insert 13 keys into 16 buckets with limit 0.75 | Rehash happens when load exceeds 0.75 (13th insert): 32 buckets, 1 rehash, all keys retrievable, load factor drops | buckets 16 -> 32, rehashes=1, load factor 0.7500 -> 0.4063, all 13 keys retrievable | PASS |
| DS-25 | ChainedHashTable | TC-15 | Insert 5,000 keys starting from 16 buckets | Repeated rehashing keeps load factor <= 0.75; every key retrievable; size 5000 | size=5000, buckets=8192, rehashes=9, load factor=0.6104, max chain=4 | PASS |
| DS-26 | ChainedHashTable | TC-16 | get/remove of a key that is not stored; null key | Explicit not-found (null); table unchanged; null key rejected by put | get/remove of missing key returned null; size still 1; null key/value rejected | PASS |
| DS-27 | ChainedHashTable | TC-17 | Composite key: put, remove, put again | After removal the key is absent; re-inserting works (re-reserve after cancellation) | key present -> removed -> absent -> re-inserted with new value R2 | PASS |
| DS-28 | ChainedHashTable | - | Hash function: negative hash codes and a custom hasher returning a negative number | Bucket index is never negative (sign bit cleared) | keys with negative/overflowing hash values stored and retrieved without errors | PASS |
| DS-29 | EventBST | TC-13 | Insert events with start times in mixed order | In-order traversal lists them chronologically | in-order=[E1, E2, E3, E4, E5], size=5, height=3 | PASS |
| DS-30 | EventBST | TC-13 | Three events with the identical start time but different IDs | Event ID is the tie-breaker: order is A, B, C; no duplicate key | in-order=[A, B, C] | PASS |
| DS-31 | EventBST | TC-13 | Insert the same key twice | Second insert is rejected (returns false); tree unchanged | first insert true, duplicate insert false, size=1 | PASS |
| DS-32 | EventBST | TC-18 | Insert 2,000 events in ascending date order (skewed tree) | Traversal still correct and chronological; height equals n (2000); no crash | 2000 ascending inserts: in-order correct, height=2000 (equals n, i.e. fully skewed) | PASS |
| DS-33 | EventBST | TC-19 | Delete a leaf, a node with one child, and a node with two children | Remaining keys stay in order; deleted events no longer listed or found | leaf, one-child, and two-child deletions done; tree A in-order=[E3, E4, E5], tree B in-order=[E1, E2, E3, E5, E6, E7] | PASS |
| DS-34 | EventBST | TC-19 | Delete a key that does not exist; search for existing and missing keys | delete returns false and changes nothing; search finds existing, returns null for missing | delete(missing)=false, size=1, search(existing)=E1, search(missing)=null | PASS |
| DS-35 | EventBST | TC-20 | Traverse, search, delete, and measure height of an empty tree | Empty list, null, false, and height 0; no error | inOrder size=0, search=null, delete=false, height=0 | PASS |
| DS-36 | EventBST | TC-13 | Random-order insert of 1,000 events, then delete every second one | In-order stays sorted throughout; size matches | seeded random inserts (seed 42) of 1000, deleted 500; remaining 500 are in correct order; height=25 | PASS |
| MD-01 | Model validation | TC-02 | Event with blank ID, ID containing '\|', blank title, capacity 0, null date | Each invalid event is rejected with IllegalArgumentException | 5 invalid events rejected | PASS |
| MD-02 | Model validation | TC-02 | Student with blank ID or blank name; valid student with padded text | Invalid rejected; valid student trimmed | blank values rejected; '  2026-0001 ' stored as '2026-0001' | PASS |
| MD-03 | Model validation | TC-22 | Event capacity 3, activeReservationCount raised to 5 (as when capacity is lowered) | availableSlots never negative; decrement below zero is rejected | capacity 3 with 5 active -> availableSlots=0; decrement at 0 rejected | PASS |
| MD-04 | Model validation | - | EventKey ordering with equal times and different IDs | Compared by date-time first, then event ID | A<B at same time; earlier time sorts first; identical keys compare equal | PASS |
| SV-01 | Reservation | TC-01 | Student S1 reserves an open event (capacity 3) with no earlier reservation | CONFIRMED; one active reservation; slots 3 -> 2; structures consistent | code=CONFIRMED, active=1, slots=2, records=1; message: Reservation confirmed (R-000001). 2 slot(s) remaining. | PASS |
| SV-02 | Reservation | TC-02 | Blank student ID, blank event ID, bad characters, unregistered student, unknown event | Each rejected with a clear code; no record created | 6 invalid requests rejected (4 INVALID_INPUT, 1 STUDENT_NOT_FOUND, 1 EVENT_UNAVAILABLE); records=0 | PASS |
| SV-03 | Reservation | TC-03 | S1 reserves the same event twice | Second request DUPLICATE_RESERVATION; active count stays 1 | second request code=DUPLICATE_RESERVATION, active=1, records=1 | PASS |
| SV-04 | Reservation | TC-08 | Reserve an event after the organizer closed it | EVENT_UNAVAILABLE; capacity and records unchanged | code=EVENT_UNAVAILABLE, records=0, active=0 | PASS |
| SV-05 | Reservation | TC-09 | Capacity 5: five students reserve, a sixth asks | Active count reaches exactly 5; the sixth is not confirmed (waitlisted) | active=5 at capacity 5; sixth request code=WAITLISTED; active still 5 | PASS |
| SV-06 | Reservation | TC-17 | Reserve, cancel, reserve the same event again | Active key removed on cancel; second reservation CONFIRMED with a new ID; two records (one cancelled) | first=R-000001 cancelled, second=R-000002 confirmed; records=2, active=1 | PASS |
| SV-07 | Reservation | TC-05 | Cancel an active reservation when nobody is waiting | CANCELLATION_SUCCESS; slot becomes available; nobody promoted | code=CANCELLATION_SUCCESS, promoted=0, slots=2 | PASS |
| SV-08 | Reservation | TC-02 | Cancel with a blank ID, an unknown ID, and an already-cancelled reservation | INVALID_INPUT, RESERVATION_NOT_ACTIVE, RESERVATION_NOT_ACTIVE; no changes | blank -> INVALID_INPUT; unknown and already-cancelled -> RESERVATION_NOT_ACTIVE; nothing changed | PASS |
| SV-09 | Reservation | TC-12 | 30 mixed reserve/cancel/waitlist/leave operations across 3 events and 10 students | After every operation the maintained counts, active keys, records and queues agree | 30 operations (seeded random, seed 7); consistency check passed after each; records=8 | PASS |
| SV-10 | Reservation | TC-14 | 500 students each reserve a large event (active-key hash table grows from 16 buckets) | 500 active keys; table rehashed; every duplicate attempt rejected; consistent | activeKeys=500, buckets=1024, rehashes=6, load factor=0.488 | PASS |
| SV-11 | Waiting list | TC-04 | Capacity 1: S1 reserves, S2 asks (full), S2 asks again | S2 WAITLISTED at position 1; repeat is ALREADY_WAITLISTED; active stays 1 | S2 code=WAITLISTED position 1; repeat -> ALREADY_WAITLISTED; active=1, waiting entries=1 | PASS |
| SV-12 | Waiting list | TC-06 | Capacity 1: S1 holds; S2, S3, S4 wait; S1 cancels, then the promoted student cancels | S2 promoted first, then S3 (FIFO); positions shift correctly | first cancel promoted S2; second promoted S3; S4 now at position 1; active=1 | PASS |
| SV-13 | Waiting list | TC-21 | S2 and S3 wait; S2 leaves; the active student cancels | S2's entry is not promoted; S3 is promoted | S2 left (second leave -> NOT_WAITLISTED); on cancellation S3 was promoted and S2 was skipped | PASS |
| SV-14 | Waiting list | TC-11 | Empty waiting queue: release a slot, process directly, leave without being queued | No failure, nothing promoted, NOT_WAITLISTED | cancel promoted 0; processReleasedSlot on empty queue returned 0; leave -> NOT_WAITLISTED | PASS |
| SV-15 | Waiting list | TC-06 | Event closed while students wait; a slot is released; the event is reopened | No promotion while closed; reopening promotes the first waiting student | closed: cancel promoted 0; reopen promoted 1 (S2 now active) | PASS |
| SV-16 | Capacity | TC-22 | Capacity 3 with 3 active and S4 waiting; organizer lowers capacity to 2; then two cancellations | CAPACITY_BELOW_ACTIVE_WARNING; reservations kept; slots never negative; S4 promoted only when active < capacity | warning returned; active stayed 3, slots=0; promotion only after active fell below 2 (S4 promoted second cancel) | PASS |
| SV-17 | Capacity | TC-22 | Raise capacity from 1 to 3 with two students waiting; capacity 0 and unknown event | UPDATED with 2 promoted; capacity 0 -> INVALID_INPUT; unknown -> EVENT_UNAVAILABLE | capacity 1 -> 3 promoted 2; invalid capacities and unknown event rejected | PASS |
| SV-18 | Catalog | TC-10 | Add 25 events (array starts at capacity 4) | Array grows 4->8->16->32 (3 resizes); all events found by hash lookup; tree and hash sizes match | size=25, capacity=32, resizes=3, hash buckets=64, tree height=25 | PASS |
| SV-19 | Catalog | TC-13 | Add events in mixed order, two with the identical start time | Chronological list is date ordered; identical times ordered by event ID | chronological order=[Z, A, B, C, D] (A before B at the same time) | PASS |
| SV-20 | Catalog | TC-07 | Search for a missing ID and a missing title, then use the catalog | Empty results, no failure, catalog still usable; present items found; blank term lists all | missing searches returned 0 results; 'e1' -> 1; 'event' -> 2; blank -> all; add still works | PASS |
| SV-21 | Catalog | TC-02 | Duplicate event ID; capacity 0; blank title; missing date | DUPLICATE_EVENT / INVALID_INPUT; catalog unchanged | 4 invalid additions rejected; catalog still has 1 event | PASS |
| SV-22 | Catalog | TC-13 | Change an event's start date and title | Date index moves the event; chronological order and title search follow | after moving A to +10 days the order is [B, C, A]; invalid updates rejected | PASS |
| SV-23 | Catalog | TC-19 | Remove an unused middle event; try to remove events that are in use or unknown | Removed from array, hash table and tree; in-use event refused; others unaffected | E2 removed; array=[E1, E3]; E3 (active + waiting) refused with EVENT_IN_USE | PASS |
| SV-24 | Actions stack | TC-12 | Create, create, cancel, then a promotion; read the recent actions | Newest first: PROMOTED, CANCELLED, CREATED, CREATED; limit returns only the newest | recent actions newest first = [PROMOTED, CANCELLED, CREATED, CREATED]; limit 2 returns the two newest; empty history returns none | PASS |
| SV-36 | Actions stack | TC-12 | S1 and S2 make reservations; read each student's recent actions, with and without a limit | Only that student's actions, newest first; limit respected; unknown student gets none | S1: [CREATED, CREATED] newest first; S2: [CANCELLED, CREATED]; limit 1 -> 1 action; unknown student -> none | PASS |
| SV-25 | Students | TC-02 | Sign in: new, same ID and name, same ID different name, invalid | CREATED, OK, INVALID_INPUT, INVALID_INPUT | new -> CREATED; same name (any case) -> OK; different name, blank ID, blank name -> INVALID_INPUT | PASS |
| SV-26 | Result flags | - | Which result codes count as success / change data | Failures and plain OK do not change data; confirmations and warnings do | success/changedData flags behave as designed for 6 sample codes | PASS |
| SV-27 | Sample data | - | Populate the sample dataset and add demo reservations | 8 events, 10 students; EV-008 closed; same-time events ordered by ID; EV-002 full with one waiting | events=8, students=10, chronological=[EV-008, EV-001, EV-002, EV-003, EV-004, EV-005, EV-006, EV-007], EV-002 active=2 with 2026-0003 waiting at position 1 | PASS |
| AL-01 | MergeSort | - | Sort 1,000 random integers (seed 11) | Result equals the reference sort; size unchanged | 1000 items sorted correctly with 9335 comparisons; first=10, last=9997 | PASS |
| AL-02 | MergeSort | - | Already sorted array of 1,024 items | Exactly n-1 = 1023 comparisons (halves already in order, merges skipped) | comparisons=1023 | PASS |
| AL-03 | MergeSort | - | Reverse sorted array of 1,024 items | Sorted; comparisons within n*log2(n) = 10,240 | sorted; comparisons=6143 (bound 10240); first=1, last=1024 | PASS |
| AL-04 | MergeSort | - | 500 items that are all equal | Unchanged order; n-1 = 499 comparisons | all-equal input kept original order; comparisons=499 | PASS |
| AL-05 | MergeSort | - | Stability: 2,000 records with only 10 distinct keys, ascending and descending | Records with equal keys keep their original relative order in both directions | ascending and descending: key order correct and equal keys kept their original order | PASS |
| AL-06 | MergeSort | - | Sizes 0, 1, 2, 3, 7 and null arguments | No failure; correct order; null array/comparator rejected | sizes 0,1,2,3,7 handled; null array and comparator rejected | PASS |
| AL-07 | MergeSort | - | Strings with mixed case, sorted ignoring case | [apple, Banana, cherry, Date] | [apple, Banana, cherry, Date] | PASS |
| AL-08 | MergeSort | - | 4,096 random items: comparison count versus the n*ceil(log2 n) bound | At most 4096*12 = 49,152 comparisons | comparisons=46748 (bound 49152) | PASS |
| AL-09 | InsertionSort (baseline) | - | Insertion sort on random, sorted, and reverse-sorted 1,000 items | Same result as merge sort; n-1 comparisons when sorted; n(n-1)/2 = 499,500 when reversed | matches merge sort; comparisons sorted=999, reversed=499500 | PASS |
| AL-24 | InsertionSort (baseline) | - | Stability: 1,000 records with 8 distinct keys | Equal keys keep their original relative order | 1000 records sorted; equal keys kept original order | PASS |
| AL-10 | BinarySearch | - | Find first, middle, last and every item in [2,4,...,2000] | Each found at its own index | all 1000 present keys found at the correct index (first=0, middle=499, last=999) | PASS |
| AL-11 | BinarySearch | TC-07 | Missing keys: below all, above all, in a gap; empty array; one-item array | -1 for every missing key; no failure on empty array | below/above/gap/empty/single-miss all returned -1; single-hit returned 0 | PASS |
| AL-12 | BinarySearch | - | Duplicates [1,2,2,2,2,3]: leftmost match and insertion points | firstIndexOf(2)=1; lowerBound: 0->0, 2->1, 3->5, 4->6 | leftmost index of 2 is 1; lowerBound results 0,1,5,6 | PASS |
| AL-13 | BinarySearch | - | 100,000 sorted even numbers: all present keys and 1,000 absent odd keys | Every present key found at its index; every absent key -1 | 100000 present keys found; 1000 absent keys returned -1 | PASS |
| AL-14 | BinarySearch | - | Count comparisons on 100,000 items | At most 18 comparisons per search (about log2 n) | worst case over 2000 searches = 18 comparisons (log2(100000) is about 16.6) | PASS |
| AL-15 | PrefixTree | - | Words data, database, datum, jav, java (value = the word); prefix queries dat / data / j / z / empty | [data, database, datum]; [data, database]; [jav, java]; []; all five in alphabetical order | prefix results are complete and in alphabetical word order; unknown prefixes return nothing | PASS |
| AL-16 | PrefixTree | - | Shared prefixes: insert data and database | 8 nodes (d,a,t,a,b,a,s,e), 2 words, 2 entries | nodes=8, words=2, entries=2 (the common prefix 'data' is stored once) | PASS |
| AL-17 | PrefixTree | - | Insert 'Data' (capital), 'DATA ' with spaces; query 'DA' | Case and surrounding spaces are normalized; one word, one entry per distinct value | 'Data' and '  DATA ' map to the same word; query 'DA' found v1 | PASS |
| AL-18 | PrefixTree | - | Remove database, then data, then absent words/values | Pruning: nodes back to 4 then 0; absent removals return false | pruning removed nodes (8 -> 4 -> 0); the 3 absent removals returned false | PASS |
| AL-19 | PrefixTree | - | Same value under two words, two values under one word, with limits | Each value reported once; limit respected | E1 (under 2 words) and E2 each reported once; limit 1 returned 1 | PASS |
| AL-20 | PrefixTree | - | tokenize: punctuation, repeated words, digits, accents, null, blank | Distinct lower-case words split at non-alphanumeric characters | tokenization handled punctuation, duplicates, digits, accents, null and blank text | PASS |
| AL-21 | PrefixTree | TC-02 | Insert a blank word or a null value | IllegalArgumentException; tree unchanged | 3 invalid inserts rejected; tree still empty | PASS |
| AL-22 | PrefixTree | - | 5,000 random words (seed 21); exact lookups and 300 random prefixes compared with a brute-force scan | Every word retrievable; every prefix result set equals the brute-force result | 5000 words stored in 15121 nodes; 300 prefix queries matched brute force exactly | PASS |
| AL-23 | PrefixTree | - | Characters outside a-z: 'naïve', 'a-b', digits | Stored and found by prefix like any other character | accented, hyphenated and numeric words found by prefix | PASS |
| SV-28 | Sort integration | - | Sort by capacity (ties) and by title, ascending and descending; catalog order afterwards | Capacity ties keep insertion order (stable) in both directions; titles sorted ignoring case; catalog not reordered | capacity asc=[B, D, A, C], desc=[A, C, B, D], title asc=[B, D, A, C]; catalog order still [A, B, C, D] | PASS |
| SV-29 | Sort integration | - | Sort by available slots after reservations (cap 3 with 2 taken; cap 3 empty; cap 2 full) | Ascending slots: E3 (0), E1 (1), E2 (3) | ascending=[E3, E1, E2], descending=[E2, E1, E3] | PASS |
| SV-30 | Sort integration | TC-13 | 300 events with unique random dates: merge sort by date versus the tree's in-order traversal | Both methods give the identical chronological order | merge sort and BST in-order traversal agree on all 300 events | PASS |
| SV-31 | Binary search integration | TC-07 | Exact title lookup: duplicates, case, spaces, missing, blank; after update and remove; index reuse | All equal titles found; misses return nothing; index rebuilt only after changes | duplicates/case/spaces handled; misses empty; index rebuilds=3 (only after changes) | PASS |
| SV-32 | PrefixTree integration | TC-07 | Autocomplete by title word; update a title; remove an event | Matches any title word, ignoring case; follows updates and removals; blank gives nothing | prefix 'DATA' -> E1,E2; 'struct' -> E1; after update 'data' -> E1 and 'mach' -> E2; removed event no longer suggested; tree nodes=47 | PASS |
| SV-33 | Algorithm cross-validation | - | 300 random events with random titles; 150 random prefixes and 100 exact titles vs brute force; 80 random updates/removals, re-check | Trie and binary search give exactly the same sets as linear scans, before and after changes; consistency passes | initial and post-change results matched brute force for 300 prefix and 200 exact-title queries; 79 changes applied; events left=273, trie nodes=158 | PASS |
| SV-35 | Binary search integration | - | Build the title index with a lookup, then ADD an event with that title, then look up again | The new event is found (index is rebuilt after an add) | index rebuilt after each add: second lookup returned [A, B]; 'another' returned [C]; rebuilds=3 | PASS |
| SV-34 | Algorithm cross-validation | - | Change a title behind the service's back (direct setter), then run the consistency check | The check reports the stale prefix-tree entry (proves the check can detect corruption) | 2 problem(s) reported, first: Event E1 is missing the title word "different" in the prefix tree. | PASS |
| PS-01 | Persistence | TC-23 | Build a rich state (quotes/commas/newline text, closed event, cancelled queue entry, promotion), save, restart, load | Loaded system is identical: events, reservations, queue order incl. cancelled entry, actions, students, date index; consistent | snapshots identical (18 lines compared); loaded=true; queue order and cancelled entry preserved; consistency check passed | PASS |
| PS-02 | Persistence | TC-23 | After loading saved data, create a reservation and check the new IDs continue the sequence | New reservation ID is one higher than the highest saved ID; no collision | saved records=4; new reservation id=R-000005 | PASS |
| PS-03 | Persistence | - | Load from a folder that has no saved data | Not loaded; clear message; system starts empty and works | loaded=false; message="No saved data found in "/tmp/eventhub-test10965189892673233277/does-not-exist". Starting with empty data."; empty system accepted a new event | PASS |
| PS-04 | Persistence | - | events.csv has a non-numeric capacity (corrupted) | Load fails with a message naming events.csv; empty structures; system usable | loaded=false; message="Saved data could not be loaded (events.csv: For input string: "abc"). Starting with empty data. The unreadable files were copied to "/tmp/eventhub-test9569849851721530790/backu… | PASS |
| PS-05 | Persistence | - | reservations.csv refers to an event that is not in events.csv | All-or-nothing: load fails and no event stays partially loaded | loaded=false; events and students loaded before the error were discarded; message="Saved data could not be loaded (reservations.csv: Reservation R-000001 refers to unknown event GHOST.). Starting wit… | PASS |
| PS-06 | Persistence | - | One of the five data files (waiting.csv) is missing; a row with the wrong column count | Both cases fail cleanly with an explanation | missing file -> "Saved data could not be loaded (waiting.csv: file is missing). Starting with empty data. The unreadable files were copied to "/tmp/eventhub-test3863022268942982640/backup-20261211-16… | PASS |
| PS-07 | Persistence | - | Data folder path points to an existing regular file, so saving is impossible | The reservation still succeeds in memory; the message carries a save warning; no exception | code=CONFIRMED, message ends with a save warning; reservation kept in memory | PASS |
| PS-08 | Persistence | - | CSV writer/reader round trip of commas, quotes, newlines, empty and Unicode fields | Every field is read back exactly as written | 3 rows x 4 fields round-tripped exactly; unterminated quote rejected | PASS |
| PS-10 | Persistence | - | events.csv is corrupted; load; then make a change and save | Unreadable files are copied to a backup folder first; the later save cannot destroy them | backup folder created with 5 files identical to the unreadable originals; a later save changed only the live files | PASS |
| PS-11 | Persistence | - | Only students.csv exists (events.csv missing) | Treated as unreadable data (not 'no saved data'); backed up; empty start | message="Saved data could not be loaded (events.csv: file is missing). Starting with empty data. The unreadable files were copied to "/tmp/eventhub-test16307255114356004337/backup-20261211-162012"." | PASS |
| PS-12 | Persistence | - | Sample-data generator pointed at a folder that already has saved data | Refuses to overwrite without --force; writes into an empty folder | existing data left unchanged; empty folder received 8 sample events | PASS |
| PS-09 | Persistence | TC-12 | Facade: every successful change is saved; failed requests are not | A new system loaded from disk shows the change; rejected requests leave the files untouched | reservation was on disk right after the call; the rejected duplicate left reservations.csv unchanged | PASS |
| GUI-01 | GUI | TC-12 | Start screen: organizer, switch user, blank student, new student, existing ID with another name | Correct workspace per role; invalid sign-ins show an error and stay on the start screen | organizer(4 tabs), student(3 tabs); blank and wrong-name sign-ins stayed on the start screen with an error | PASS |
| GUI-02 | GUI | TC-12 | Student browses: all five search modes and the sort options | Each mode returns the right events and names its technique; sorting and direction change the order | 5 search modes verified (method names shown); title asc/desc, tree order and capacity desc orders verified | PASS |
| GUI-03 | GUI | TC-12 | Student reserves, repeats, joins a full event's waiting list, leaves it, tries a closed event | Confirmation, duplicate error, waiting position, leave (with confirm Yes/No), closed-event error | confirmed, duplicate rejected, waitlisted at #2, leave declined then accepted, closed event rejected | PASS |
| GUI-04 | GUI | TC-12 | Student's My reservations tab: cancel (promotes the next student), cancel again, leave waiting list | Tables show real data; promotion visible to the other student; second cancel is refused | cancel asked for confirmation, promoted the waiting student, table refreshed, second cancel refused | PASS |
| GUI-05 | GUI | TC-12 | Student on the waiting list: waiting table and leave from My reservations | Waiting table shows the place; leaving removes it | waiting table showed EV-002 at place 1; leaving emptied it | PASS |
| GUI-06 | GUI | TC-12 | Organizer: add (valid, duplicate ID, blank title), edit, change capacity below reservations | Form validates through the service; list refreshes; warning shown for reduced capacity | added EV-100; duplicate and blank title rejected; edit changed title not ID; reduced capacity gave a warning and kept reservations | PASS |
| GUI-07 | GUI | TC-12 | Organizer: close (declined, then accepted), student blocked, reopen, remove unused and in-use events | Status toggles with confirmation; closed blocks students; in-use event cannot be removed | close declined/accepted, student blocked, reopened; EV-007 removed; EV-001 (reserved) refused with EVENT_IN_USE | PASS |
| GUI-08 | GUI | TC-12 | Organizer tabs: reservations and waiting list of EV-002, cancel for a student, activity stack, monitor, consistency check | Tables show real records; cancelling promotes the waiting student; activity is newest first; monitor numbers match the services | EV-002 showed 2 records and 1 waiting; cancel promoted the waiter; activity newest-first PROMOTED, CANCELLED; monitor and consistency check agree with the services | PASS |
| GUI-09 | GUI | TC-12 | Reserve through the GUI, then start a brand-new system from the same data folder | The reservation made in the GUI is on disk and restored | reservation made in the GUI was present after loading the data folder into a new system | PASS |
| GUI-11 | GUI | TC-12 | Event form: Save with an invalid value, Save with a valid value, press Cancel | The form stays open after a rejected Save, closes after an accepted Save, and closes on Cancel | rejected save kept the form open; accepted save closed it and stored the event; cancel closed without adding | PASS |
| GUI-12 | GUI | TC-12 | Student opens My recent actions (sample data holds actions of two students) | Only the student's own actions, newest first; organizer still sees everyone's | student saw only their own 2 actions (then 3 after a new reservation, newest first); organizer saw all 5 | PASS |
| GUI-10 | GUI | - | A screen action throws an unexpected exception | Error message shown; no exception escapes | message shown: ERROR [Unexpected problem]: Something went wrong: IllegalSta... | PASS |
