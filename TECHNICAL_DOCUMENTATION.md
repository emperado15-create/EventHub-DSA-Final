# EventHub — Technical Documentation

Audience: the group (for the manuscript and the video presentation) and the instructor (for code review).
Everything below describes **the code as it is**. Where a number comes from a test or a benchmark, the source file is named. Where something is a limitation or an assumption, it says so.

Group members: Emperado, Jhonie P. · Palces, Jhemrex · Suarez, Neljhun.

---

## 1. What EventHub is

EventHub is a Java Swing desktop application for reserving seats at campus events. Students browse and search events, reserve a place, join a first-in-first-out waiting list when an event is full, and cancel. An organizer creates and manages events and sees reservations, waiting lists, recent actions and the live state of the data structures. Data is saved to local CSV files.

The project exists to **demonstrate custom data structures and algorithms in a working system**. Nothing in the core uses `java.util` collections for the data structures or algorithms (see 8 for the few supporting uses).

## 2. Architecture

```
                 +-----------------------------------------------+
                 |  gui    (Swing screens; no business rules)     |
                 +------------------------+----------------------+
                                          |  calls
                 +------------------------v----------------------+
                 |  service.EventHubSystem  (facade: runs a       |
                 |  service, then saves if data changed)          |
                 +----------+-----------------------+------------+
                            |                       |
          +-----------------v-----+      +----------v--------------+
          | EventCatalogService   |      | ReservationService      |
          | events, search, sort  |<-----+ reservations, waiting   |
          +----+---------+--------+      | lists, students, actions|
               |         |               +----------+--------------+
   +-----------v--+  +---v----------+               |
   | ds (6 custom |  | algo (merge  |<--------------+
   | structures)  |  | sort, binary |
   +--------------+  | search,      |        +----------------------+
                     | prefix tree) |        | storage.FileStorage  |
                     +--------------+        | CSV save/load/backup |
                                             +----------------------+
```

| Package | Responsibility | Files (lines) |
|---|---|---|
| `eventhub.model` | Records and classes for events, reservations, waiting entries, students, actions, enums | 10 (208) |
| `eventhub.ds` | The six custom data structures | 6 (786) |
| `eventhub.algo` | Merge sort, insertion sort (baseline), binary search, prefix tree | 4 (389) |
| `eventhub.util` | Input validation | 1 (57) |
| `eventhub.service` | Business rules, search/sort entry point, facade, sample data | 8 (1,177) |
| `eventhub.storage` | CSV reader/writer, file persistence | 2 (271) |
| `eventhub.gui` | Swing screens and dialogs | 16 (1,502) |
| `eventhub.test` | Test programs, screenshot renderer | 9 (2,691) |
| `eventhub.benchmark` | Benchmark runner | 1 (464) |

Separation rules that hold in the code: the GUI never sorts, searches or applies reservation rules (it calls `EventCatalogService.query(...)` and the facade); the services never touch files; only `FileStorage` reads or writes files; every user-visible outcome is a `Result` object (no exceptions for ordinary problems).

### 2.1 Flow of one request (reserve)

1. Student selects an event and presses *Reserve* in `EventBrowserPanel`.
2. `EventHubSystem.requestReservation(studentId, eventId)` calls `ReservationService.requestReservation`.
3. The service validates the IDs, checks the student is registered (hash table), finds the event (hash table), checks it is open, checks for an existing active reservation (hash table key `studentId|eventId`), then either creates the reservation (linked list head, hash table, event count, stack action) or enqueues a waiting entry (linked queue).
4. The service returns a `Result` (`CONFIRMED`, `WAITLISTED`, `DUPLICATE_RESERVATION`, `EVENT_UNAVAILABLE`, …).
5. If the result changed data, the facade calls `FileStorage.save(...)`; a save failure is appended to the message as a warning (the change stays in memory).
6. The GUI shows the result in a dialog (information, warning or error style) and refreshes every tab.

## 3. Data structures (all custom, in `eventhub.ds`)

| # | Class | Used for | Main operations and cost | Notes |
|---|---|---|---|---|
| 1 | `DynamicArray<T>` | Event catalog; snapshots and result lists everywhere | `get`/`set` O(1); `add` amortized O(1) (one add that triggers a resize is O(n)); `removeAt` O(n); `findFirst`/`indexOf` O(n) | Initial capacity **4**, growth **×2**. `resizeCount()` and `capacity()` feed the monitor. Invalid index throws `IndexOutOfBoundsException`. |
| 2 | `SinglyLinkedList<T>` | Reservation records (newest at the head); value lists inside the prefix tree | `addFirst` O(1); `addLast`, `insertAt`, `removeAt`, `get`, `findFirst`, `removeFirstMatch` O(n) | Head pointer only. Finding a reservation by ID walks the list. |
| 3 | `ArrayStack<T>` | Recent reservation actions | `push` amortized O(1), `pop`, `peek` O(1) | Initial capacity 8, doubling. `pop`/`peek` on empty return `null`. Iteration is newest to oldest. Unbounded; the GUI shows the last 100. |
| 4 | `LinkedQueue<T>` | One waiting list per event (field of `Event`) | `enqueue`, `dequeue`, `peek` O(1); `contains`, `findFirst` O(n) | `dequeue`/`peek` on empty return `null`. The rear pointer is reset when the queue empties (tested). Leaving the list marks the entry cancelled; it is skipped when it reaches the front. |
| 5 | `ChainedHashTable<K,V>` | Event ID index; active-reservation index (`studentId|eventId`); student registry; membership sets | `put`/`get`/`remove` O(1) average, O(n) worst case | Polynomial hash, **multiplier 31**, sign bit cleared, modulo bucket count; **16** initial buckets; **rehash (double) when load factor > 0.75**. Separate chaining, new entry at the chain head. Null keys/values rejected. `get`/`remove` of a missing key return `null`. |
| 6 | `EventBST` | Date index for chronological browsing | `insert`, `search`, `delete`, `inOrder`, `height` — all **recursive**; O(h) each, O(n) for traversal, where h is the height | Key `EventKey(startDateTime, eventId)`; the event ID breaks ties. Duplicate keys rejected. **Not self-balancing**: ascending insertion gives h = n (measured in B3). Height counts levels (empty = 0). |

Model validation (`eventhub.util.Validators`, `eventhub.model.*`): IDs use letters, digits, `.`, `_`, `-` (max 30), so the `|` used in composite keys can never occur inside an ID. Titles ≤ 100 characters, descriptions ≤ 500, names ≤ 60, capacity ≥ 1.

## 4. Algorithms (in `eventhub.algo`)

Full per-algorithm notes: `docs/ALGORITHMS.md`. Summary:

**Merge sort** (`MergeSort`, divide and conquer, sorting). Divide at the middle; stop at 0–1 items; merge through a buffer taking the left item on ties, so it is **stable**. Skips the merge when the halves are already in order, so sorted input costs n−1 comparisons. O(n log n) time, O(n) extra space. Used by `EventCatalogService.sortedEvents/applyOrder` (title, start date, capacity, available places; ascending or descending) and to build the title index. The comparison count is returned (tests and benchmarks use it).

**Binary search** (`BinarySearch`, searching). Iterative; works on an array sorted by the same order as its comparison function; returns the **leftmost** match or −1; `lowerBound` gives the insertion point. O(log n). Used by `findByExactTitle` on a title-sorted index that is rebuilt lazily after any change and reused until the next change.

**Prefix tree** (`PrefixTree`, advanced technique). Stores every word of every event title (lower-cased; split at non-letter/digit characters). Nodes use first-child/next-sibling lists kept in character order, so memory is proportional to the characters stored, any character is allowed, and results come out in alphabetical word order. Insert/lookup O(L·s) average (the "already stored?" check is a hash table); remove O(L·s + k) for k events sharing the word; a prefix query is O(P·s) to reach the prefix node plus O(m) for the m values below it, **with an optional result limit** (autocomplete uses it). Unused nodes are pruned on removal. Used by `suggestByTitlePrefix`. Matches **words**, not arbitrary substrings.

**Insertion sort** (`InsertionSort`) is only the benchmark baseline for sorting; no feature calls it.

**Linear search** (`DynamicArray.findFirst/indexOf`, `EventCatalogService.search`) remains in use for substring/ID-contains search, where order does not help.

> **Instructor approval:** the memo requires an instructor-approved advanced technique. **No approval is recorded in the project files.** Do not state in the manuscript that the choice was approved unless the group has the instructor's reply.

### 4.1 Where each technique is reachable in the GUI

| GUI control | Service call | Technique |
|---|---|---|
| Search → *Title contains (linear search)* | `query(CONTAINS, …)` → `search` | Linear scan of the array |
| Search → *Event ID (hash table)* | `query(EVENT_ID, …)` → `findById` | Hash table |
| Search → *Exact title (binary search)* | `query(EXACT_TITLE, …)` → `findByExactTitle` | Merge-sorted index + binary search |
| Search → *Title word starts with (prefix tree)* (live as you type) | `query(TITLE_WORD_PREFIX, …)` → `suggestByTitlePrefix` | Prefix tree |
| Sort by → *Title / Start date / Capacity / Available places (merge sort)* | `applyOrder` | Merge sort |
| Sort by → *Start date (tree traversal)* | `applyOrder` with `DATE_TREE` | BST in-order traversal |
| Status line under the controls | `SearchOutcome.method()` / `nanos()` | Shows which technique ran and how long it took |
| Reservation / waiting list / actions | `ReservationService` | Linked list, hash table, queue, stack |
| *Data-structure monitor* tab | `ReservationService.stats()` | Live sizes, capacities, load factors, heights |

## 5. Reservation rules (as implemented and tested)

* **Reserve:** invalid or unregistered input and unknown/closed events are rejected. An existing active reservation for the same student and event → `DUPLICATE_RESERVATION`. If active count < capacity → confirmed. Otherwise the student joins the waiting list (`WAITLISTED`, with position); a repeat request → `ALREADY_WAITLISTED`.
* **Cancel:** marks the reservation cancelled, removes its active key, decrements the count, records the action, then **promotes** waiting students in FIFO order while places are free. Entries whose student left the list, or who already hold an active reservation, are skipped. A promoted student receives an active reservation immediately.
* **Leave waiting list:** the entry is marked cancelled and is never promoted.
* **Capacity change:** raising it promotes waiting students at once. Lowering it **below the number of active reservations** keeps all reservations, accepts no new ones until the active count falls below the capacity, and returns the warning `CAPACITY_BELOW_ACTIVE_WARNING`.
* **Closed event:** rejects reservations and promotes nobody; **reopening promotes** waiting students into free places.
* **Event removal:** refused while the event has active reservations or waiting students (`EVENT_IN_USE`). Cancelled reservation records are kept as history and show "(removed event)".
* **Students:** an ID and a name. The first sign-in registers them; the same ID with a different name is rejected. This is identification, **not authentication**.
* **Consistency self-check** (`checkConsistency`, also a button in the monitor): maintained active counts vs. active records, active-key table vs. list, waiting entries vs. active reservations, and array vs. hash table vs. date tree vs. prefix tree vs. title index.

## 6. Persistence (`eventhub.storage`)

Five UTF-8 CSV files in the data folder (default `data/`): `events.csv`, `students.csv`, `reservations.csv` (oldest first), `waiting.csv` (queue order per event, including cancelled entries), `actions.csv` (oldest first). Quoting handles commas, quotes and line breaks.

* Active counts, the active-key hash table and the ID counters (`R-000001`, `W-000001`) are **rebuilt while loading**, never stored.
* **Autosave:** after every successful change the facade rewrites all five files (each through a temporary file that is then moved into place).
* **Loading is all-or-nothing:** a missing file, wrong column count, bad value or a reservation that refers to an unknown event discards everything loaded so far and starts empty.
* **Unreadable data is never silently overwritten:** if any data file exists but loading fails, the files are first copied to `data/backup-yyyyMMdd-HHmmss/`, and the start-up warning names that folder.
* No saved data at all → starts empty with a note on the start screen.
* The sample-data generator refuses to write into a folder that already holds data unless `--force` is given.

## 7. GUI (`eventhub.gui`, Swing, no external libraries)

`MainFrame` (the window) → `AppRoot` (start screen ↔ workspace) → `StartPanel` / `Workspace`. A student sees **Browse events**, **My reservations**, **My recent actions**. The organizer sees **Manage events**, **Reservations & waiting lists**, **Recent activity**, **Data-structure monitor**. Organizer access is a **role choice on the start screen with no password** (see `KNOWN_LIMITATIONS.md`).

* All pop-ups go through the `Dialogs` interface (`SwingDialogs` by default), which is what makes the GUI testable without blocking windows.
* Confirmation is requested before cancelling, leaving a waiting list, closing or removing an event.
* Warning style is used for `CAPACITY_BELOW_ACTIVE_WARNING`; error style for rejected requests; unexpected exceptions are caught by `Ui.guarded` and shown as a message.
* Tables are read-only and keep the exact order produced by the services (no column sorting by the table itself).

## 8. Uses of `java.util` and other supporting code

Core structures and algorithms do not use `java.util` collections. Supporting uses: `ArrayList` for the *output* list of `EventBST.inOrder()`; `Comparator`/`Function`/`Predicate` interfaces; `LocalDateTime`; `Random`/`HashMap`/`ArrayList` inside **benchmarks and tests as reference points or reference answers only**.

## 9. Implemented requirements vs. the manuscript's FR/NFR tables

Statuses refer to this code. "Verified by" names tests (IDs in `TEST_REPORT.md`).

| ID | Requirement (manuscript wording shortened) | Status | Where / verified by |
|---|---|---|---|
| FR-01 | Browse events | Implemented | `EventBrowserPanel`; GUI-02 |
| FR-02 | Search by ID or title | Implemented, five search modes | `query`; SV-20, SV-31, SV-32, GUI-02 |
| FR-03 | Event details, status, capacity, remaining places | Implemented | table columns and details panel; GUI-03 |
| FR-04 | Submit reservation after validation | Implemented | `requestReservation`; SV-01, SV-02, SV-05 |
| FR-05 | Prevent duplicates | Implemented | SV-03, SV-10 |
| FR-06 | Full event → waiting list | Implemented | SV-11, GUI-03 |
| FR-07 | Cancel reservation | Implemented | SV-07, SV-08, GUI-04 |
| FR-08 | FIFO waiting-list processing | Implemented | SV-12, SV-15, SV-16 |
| FR-09 | Create/update/close event, set capacity | Implemented (organizer role) | SV-21…SV-23, GUI-06, GUI-07, GUI-11 |
| FR-10 | View reservation status / counts / records | Implemented | My reservations, organizer reservations tab; GUI-04, GUI-05, GUI-08 |
| FR-11 | Recent actions, newest first | Implemented for students (own actions) and organizer (all) | SV-24, SV-36, GUI-08, GUI-12 |
| FR-12 | Leave waiting list, never promoted | Implemented | SV-13, GUI-03, GUI-05 |
| FR-13 | Chronological browsing via the date index | Implemented (*Start date (tree traversal)*) | SV-19, SV-22, SV-30, GUI-02 |
| FR-14 | Save and load, queue order survives restart | Implemented | PS-01 … PS-12, GUI-09 |
| NFR-01 | Capacity never exceeded | Verified by tests and the consistency check | SV-05, SV-09, SV-16 |
| NFR-02 | Data integrity | Consistency check run after random operation sequences | SV-09, SV-10 |
| NFR-03 | Usability | Implemented; **no usability study was done** | — |
| NFR-04 | Separation of responsibilities | Implemented (section 2) | code structure |
| NFR-05 | No unhandled failure on invalid/empty data | Implemented | many tests; GUI-10 |
| NFR-06 | Measured performance, no fabricated data | Done on one machine | `BENCHMARK_REPORT.md` |
| NFR-07 | Runnable from documented setup | Scripts provided; **Windows scripts were not run on Windows** | `README.md` |
| NFR-09 | Only ID and name stored; organizer functions only for the organizer role | Data minimisation: yes. **Role separation is not enforced** (anyone can pick "organizer") | `KNOWN_LIMITATIONS.md` |
| NFR-10 | Compatibility | Tested on **OpenJDK 21, Linux** only | `TEST_REPORT.md` |

## 10. Facts the manuscript must match (for the document writers)

1. **No application existed at the Prelim or Midterm stages.** The system was built in full during the Final Term. The manuscript must not describe a Prelim/Midterm build, defense or correction cycle that did not happen.
2. Package names: `eventhub.model`, `.ds`, `.algo`, `.util`, `.service`, `.storage`, `.gui`, `.test`, `.benchmark`. The class names of the six structures are `DynamicArray`, `SinglyLinkedList`, `ArrayStack`, `LinkedQueue`, `ChainedHashTable`, `EventBST`.
3. Parameter values (initial capacity 4, growth ×2, multiplier 31, 16 buckets, limit 0.75, stack initial capacity 8, ID rules) are in section 3. They resolve the manuscript's `[CONFIRM]` placeholders; the full list is in `docs/DECISIONS.md`.
4. Technique choices for the Final Term: merge sort, binary search, prefix tree (approval **not** recorded).
5. `EventBST.inOrder()` returns a `java.util.List<Event>`; results of searches are `DynamicArray<Event>`.
6. Test IDs in the manuscript (TC-01…TC-25) map to the test IDs in `TEST_REPORT.md` through its "Related manuscript test" column. Results shown in the manuscript must be the actual results in that report.
7. Benchmark figures must come from `BENCHMARK_REPORT.md` / `benchmark-results/*.csv` and must state the machine they were measured on (ideally re-run on the group's own computer).
8. Screenshots in `docs/screenshots/` were rendered off-screen from the real screens in a Linux environment. Retake them from the running application on Windows for the manuscript.

## 11. How to verify claims

| Claim | Evidence |
|---|---|
| Structures behave as documented | `DataStructureTests` (DS-xx), `AlgorithmTests` (AL-xx) |
| Rules in section 5 | `ServiceTests` (SV-xx) |
| Persistence and safety | `PersistenceTests` (PS-xx) |
| GUI behaviour | `GuiTestsMain` (GUI-xx) |
| Performance statements | `benchmark-results/*.csv`, `BENCHMARK_REPORT.md` |
| Test results | `test-results/results.csv`, `test-results/gui-results.csv`, `TEST_REPORT.md` |
