# EventHub build decisions (resolves manuscript [CONFIRM] items from the ACTUAL code)

Values below come from the code written in Step 1. Update the manuscript to match them.

| Manuscript [CONFIRM] item | Actual value in code | Where |
|---|---|---|
| Resizable array initial capacity | 4 | DynamicArray.DEFAULT_CAPACITY |
| Resizable array growth factor | 2 (doubling) | DynamicArray.GROWTH_FACTOR |
| Hash function multiplier | 31, sign bit cleared, then modulo bucket count | ChainedHashTable.hash |
| Hash table initial buckets | 16 | ChainedHashTable.DEFAULT_BUCKETS |
| Hash table load-factor limit | 0.75 (rehash when size/buckets > 0.75; buckets double) | ChainedHashTable |
| Collision resolution | Separate chaining, new entry at chain head | ChainedHashTable.put |
| Class names (Figure 3.6) | DynamicArray, SinglyLinkedList, ArrayStack, LinkedQueue, ChainedHashTable, EventBST | eventhub.ds |
| Package names | eventhub.model, eventhub.ds, eventhub.util, eventhub.test (more in later steps) | src/ |
| Java version | Source uses records (Java 16+); built and tested on OpenJDK 21 | README |
| Empty stack/queue pop/peek | return null (no exception) | ArrayStack, LinkedQueue |
| Hash miss | get/remove return null | ChainedHashTable |
| Tree height definition | number of levels (empty = 0) | EventBST.height |
| BST duplicate policy | reject (insert returns false) | EventBST.insert |
| Identifier rule | letters, digits, '.', '_', '-' only, max 30 chars (so '|' never appears in a key) | Validators |

Not yet decided / not yet built: storage format, organizer access mechanism, capacity-reduction rule,
missing-data-file behavior, GUI framework (planned: Swing), monitor items, test dataset sizes, benchmark environment.

## Step 2 decisions (services, storage, sample data)

| Manuscript [CONFIRM] item / open point | Actual decision in code | Where |
|---|---|---|
| Storage format | 5 CSV files in a data folder: events, students, reservations, waiting, actions (UTF-8, quoted fields) | storage.FileStorage |
| Saved vs rebuilt | Active counts and the active-key hash table are rebuilt on load, never stored | ReservationService.restoreReservation |
| Missing data file(s) | Start with empty data; message "No saved data found ..." (all files absent) | FileStorage.load |
| Corrupted / incomplete file | All-or-nothing: nothing is loaded, system starts empty, message names the file | EventHubSystem.load |
| Save timing | After every successful change (EventHubSystem); services are file-free | EventHubSystem |
| Save failure | Operation succeeds in memory; result message carries a warning | EventHubSystem.saved |
| Capacity reduced below active count | Keep reservations, return CAPACITY_BELOW_ACTIVE_WARNING, accept no new ones until active < capacity | ReservationService.updateCapacity |
| Capacity raised | Waiting students promoted FIFO immediately | ReservationService.updateCapacity |
| Closed event | Rejects reservations; promotes nobody; reopening promotes | ReservationService.setEventStatus |
| Auto-promotion | Matches manuscript: promoted student gets an ACTIVE reservation immediately | processReleasedSlot |
| Leaving the waiting list | Entry marked CANCELLED and skipped later (queue cannot remove from the middle) | leaveWaitingList |
| Event removal | Only when no active reservations and nobody waiting; cancelled records stay as history | EventCatalogService.removeEvent |
| Student identification | Student ID + name; first sign-in registers; same ID with a different name is rejected. NOT secure authentication | ReservationService.signIn |
| Organizer access mechanism | Role selection on the start screen, no password (so no credentials in the public repo). To be built in the GUI step and stated as a limitation | (GUI step) |
| ID formats | Reservations R-000001, waiting entries W-000001 (counters restored from saved IDs) | ReservationService |
| Event search | Linear search: ID equals term or title contains term (ignore case); blank lists all | EventCatalogService.search |
| Monitor items | Event array size/capacity/resizes, event hash size/buckets/load/rehashes/max chain, tree size/height, record count, active keys + hash stats, action stack size, student count | StructureStats |
| Test dataset | Sample data: 8 events (2 at the same time, one capacity 2, one closed), 10 students | SampleData |
| Consistency self-check | checkConsistency() compares counts, active keys, records, queues, array/hash/tree | services |

Still open: GUI framework confirmation (Swing planned), benchmark environment (record on the group's own laptop),
Final Term algorithms (merge sort, binary search, prefix tree) pending instructor approval.

## Step 3 decisions (Final Term algorithms)

| Item | Decision | Where |
|---|---|---|
| Sorting algorithm | Merge sort (stable, divide and conquer) | algo.MergeSort |
| Searching algorithm | Binary search on a lazily rebuilt title-sorted index; linear search kept for ID/substring search | algo.BinarySearch, EventCatalogService |
| Advanced technique | Prefix tree for title-word autocomplete | algo.PrefixTree |
| Sort fields | Title (ignore case), start date, capacity, available slots; ascending or descending | EventCatalogService.SortField |
| Tie handling | Stability: equal keys keep catalog (insertion) order, also when descending | MergeSort |
| Exact title match | Ignores case and surrounding spaces; all events with that title are returned | findByExactTitle |
| Autocomplete matching | Any title WORD starting with the prefix; blank prefix returns nothing | suggestByTitlePrefix |
| Baseline for benchmarks | InsertionSort (not used by features) | algo.InsertionSort |
| Instructor approval | NOT YET CONFIRMED by the group - record the answer | (docs) |

## Final integration decisions

| Item | Decision | Where |
|---|---|---|
| GUI framework | Java Swing, no external libraries | eventhub.gui |
| GUI structure | Screens are plain panels (AppRoot, EventFormPanel) so they can be tested without opening a window; MainFrame/EventFormDialog are thin wrappers | gui |
| Pop-ups | All dialogs go through the Dialogs interface (tests substitute a recorder) | gui.Dialogs |
| Search entry point | EventCatalogService.query(mode, text, sortField, ascending) returns SearchOutcome(events, method, nanos) | service |
| Sort options | Merge sort by title / start date / capacity / available places; DATE_TREE = BST in-order traversal | service |
| Recent actions for students | Students see only their own actions (stack filtered); organizer sees all | ReservationService.recentActionsForStudent |
| Unreadable saved data | Copied to data/backup-yyyyMMdd-HHmmss before anything can overwrite it | EventHubSystem.load |
| Demo data | Shipped in sample-data/; run.bat/run.sh copy it to data/ on first run; data/ is git-ignored | scripts |
| Java version | Source level 17 (records); tested on OpenJDK 21 | build scripts |
| PrefixTree duplicate check | Hash table per word node (the list scan was quadratic) | algo.PrefixTree |
| Organizer access | Role selection, no password (disclosed limitation) | gui.StartPanel |
