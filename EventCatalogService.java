package eventhub.service;

import eventhub.algo.BinarySearch;
import eventhub.algo.MergeSort;
import eventhub.algo.PrefixTree;
import eventhub.ds.ChainedHashTable;
import eventhub.ds.DynamicArray;
import eventhub.ds.EventBST;
import eventhub.model.Event;
import eventhub.model.EventKey;
import eventhub.service.Result.Code;
import eventhub.util.Validators;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Maintains basic event information. Three custom structures hold references to the same
 * Event objects and are always updated together:
 * <ul>
 *   <li>DynamicArray - the primary catalog (insertion order, browsing, linear search)</li>
 *   <li>ChainedHashTable - lookup by event ID in O(1) average</li>
 *   <li>EventBST - date-ordered index for chronological browsing</li>
 * </ul>
 * Final Term additions that use the same events:
 * <ul>
 *   <li>PrefixTree - every word of every title, for autocomplete (advanced technique)</li>
 *   <li>Title index - a title-sorted array built with merge sort and searched with binary search;
 *       it is rebuilt lazily after any change and reused until the next change</li>
 *   <li>sortedEvents - merge sort of a snapshot by title, start date, capacity or available slots</li>
 * </ul>
 */
public class EventCatalogService {
    private final DynamicArray<Event> events = new DynamicArray<>();
    private final ChainedHashTable<String, Event> eventTable = new ChainedHashTable<>();
    private final EventBST dateIndex = new EventBST();
    private final PrefixTree<Event> titleWords = new PrefixTree<>(Event::getEventId);
    private DynamicArray<Event> titleIndex = new DynamicArray<>();
    private boolean titleIndexDirty = true;
    private int titleIndexRebuilds;

    /** Fields the event list can be sorted by. */
    public enum SortField {
        TITLE, START_DATE, CAPACITY, AVAILABLE_SLOTS,
        /** Chronological order read from the date tree (in-order traversal), not sorted. */
        DATE_TREE
    }

    /** Validates and adds a new event. */
    public Result addEvent(String eventId, String title, String description,
                           LocalDateTime start, int capacity) {
        Event event;
        try {
            event = new Event(eventId, title, description, start, capacity);
        } catch (IllegalArgumentException ex) {
            return Result.fail(Code.INVALID_INPUT, ex.getMessage());
        }
        return register(event);
    }

    /** Adds an already-built event to all three structures (also used when loading saved data). */
    public Result register(Event event) {
        if (eventTable.containsKey(event.getEventId())) {
            return Result.fail(Code.DUPLICATE_EVENT,
                    "An event with ID " + event.getEventId() + " already exists.");
        }
        events.add(event);
        eventTable.put(event.getEventId(), event);
        dateIndex.insert(event.key(), event);
        indexTitle(event);
        return Result.ok(Code.CREATED, "Event added: " + event.getTitle() + ".");
    }

    /** Changes title, description and start time. A changed start time moves the event in the date index. */
    public Result updateEventDetails(String eventId, String title, String description, LocalDateTime start) {
        Event event = findById(eventId);
        if (event == null) {
            return Result.fail(Code.EVENT_UNAVAILABLE, "Event not found.");
        }
        String newTitle;
        String newDescription;
        try {
            newTitle = Validators.requireText("Event title", title, 100);
            newDescription = Validators.optionalText("Description", description, 500);
            if (start == null) {
                throw new IllegalArgumentException("Start date and time are required.");
            }
        } catch (IllegalArgumentException ex) {
            return Result.fail(Code.INVALID_INPUT, ex.getMessage());
        }
        dateIndex.delete(event.key());          // old key out ...
        unindexTitle(event);                    // old title words out ...
        event.setTitle(newTitle);
        event.setDescription(newDescription);
        event.setStartDateTime(start);
        dateIndex.insert(event.key(), event);   // ... new key in
        indexTitle(event);                      // ... new title words in
        return Result.ok(Code.UPDATED, "Event updated: " + event.getTitle() + ".");
    }

    /**
     * Removes an event from all three structures. Refused while the event still has active
     * reservations or students waiting. Cancelled reservation records are kept as history.
     */
    public Result removeEvent(String eventId) {
        Event event = findById(eventId);
        if (event == null) {
            return Result.fail(Code.EVENT_UNAVAILABLE, "Event not found.");
        }
        if (event.getActiveReservationCount() > 0 || event.getWaitQueue().contains(w -> w.isWaiting())) {
            return Result.fail(Code.EVENT_IN_USE,
                    "This event still has active reservations or waiting students. Close it instead.");
        }
        int index = events.indexOf(e -> e.getEventId().equals(event.getEventId()));
        events.removeAt(index);
        eventTable.remove(event.getEventId());
        dateIndex.delete(event.key());
        unindexTitle(event);
        return Result.ok(Code.REMOVED, "Event removed: " + event.getTitle() + ".");
    }

    /** O(1) average lookup through the hash table; null if the ID is blank or unknown. */
    public Event findById(String eventId) {
        if (eventId == null) {
            return null;
        }
        return eventTable.get(eventId.trim());
    }

    /**
     * Linear search over the catalog. A blank term returns every event. Otherwise an event matches
     * when its ID equals the term or its title contains the term (ignoring case). O(n).
     */
    public DynamicArray<Event> search(String term) {
        DynamicArray<Event> found = new DynamicArray<>();
        String needle = term == null ? "" : term.trim().toLowerCase();
        for (Event e : events) {
            if (needle.isEmpty()
                    || e.getEventId().equalsIgnoreCase(needle)
                    || e.getTitle().toLowerCase().contains(needle)) {
                found.add(e);
            }
        }
        return found;
    }

    /**
     * Snapshot of the catalog in the requested order. TITLE, START_DATE, CAPACITY and AVAILABLE_SLOTS use
     * merge sort (stable: ties keep catalog order); DATE_TREE reads the date tree in order. The catalog
     * itself is not reordered.
     */
    public DynamicArray<Event> sortedEvents(SortField field, boolean ascending) {
        return applyOrder(allEvents(), field, ascending);
    }

    /** Orders a list of events (such as search results). A null field keeps the given order. */
    public DynamicArray<Event> applyOrder(DynamicArray<Event> source, SortField field, boolean ascending) {
        if (field == null) {
            return source;
        }
        if (field == SortField.DATE_TREE) {
            ChainedHashTable<String, Boolean> wanted = new ChainedHashTable<>();
            for (Event e : source) {
                wanted.put(e.getEventId(), Boolean.TRUE);
            }
            DynamicArray<Event> inTreeOrder = new DynamicArray<>();
            for (Event e : dateIndex.inOrder()) {
                if (wanted.containsKey(e.getEventId())) {
                    inTreeOrder.add(e);
                }
            }
            if (ascending) {
                return inTreeOrder;
            }
            DynamicArray<Event> reversed = new DynamicArray<>(Math.max(1, inTreeOrder.size()));
            for (int i = inTreeOrder.size() - 1; i >= 0; i--) {
                reversed.add(inTreeOrder.get(i));
            }
            return reversed;
        }
        DynamicArray<Event> copy = new DynamicArray<>(Math.max(1, source.size()));
        for (Event e : source) {
            copy.add(e);
        }
        Comparator<Event> order = comparatorFor(field);
        MergeSort.sort(copy, ascending ? order : order.reversed());
        return copy;
    }

    /**
     * One entry point for the GUI: search with the chosen technique, then order the results.
     * A blank search text (or mode ALL) returns every event.
     */
    public SearchOutcome query(SearchMode mode, String term, SortField field, boolean ascending) {
        long started = System.nanoTime();
        String text = term == null ? "" : term.trim();
        DynamicArray<Event> found;
        String method;
        if (mode == null || mode == SearchMode.ALL || text.isEmpty()) {
            found = allEvents();
            method = "All events";
        } else {
            switch (mode) {
                case CONTAINS:
                    found = search(text);
                    method = "Linear search through the event array";
                    break;
                case EVENT_ID:
                    found = new DynamicArray<>();
                    Event byId = findById(text);
                    if (byId != null) {
                        found.add(byId);
                    }
                    method = "Hash table lookup by event ID";
                    break;
                case EXACT_TITLE:
                    found = findByExactTitle(text);
                    method = "Binary search on the title-sorted index";
                    break;
                case TITLE_WORD_PREFIX:
                    found = suggestByTitlePrefix(text, 0);
                    method = "Prefix tree (title words)";
                    break;
                default:
                    throw new IllegalArgumentException("Unknown search mode.");
            }
        }
        DynamicArray<Event> ordered = applyOrder(found, field, ascending);
        if (field == SortField.DATE_TREE) {
            method += ", ordered by tree traversal";
        } else if (field != null) {
            method += ", ordered by merge sort";
        }
        return new SearchOutcome(ordered, method, System.nanoTime() - started);
    }

    /**
     * All events whose title equals the given text (ignoring case), found by binary search on the
     * title-sorted index. Returns an empty array when there is no such title.
     */
    public DynamicArray<Event> findByExactTitle(String title) {
        DynamicArray<Event> found = new DynamicArray<>();
        if (title == null || title.isBlank()) {
            return found;
        }
        String key = title.trim();
        ensureTitleIndex();
        int i = BinarySearch.firstIndexOf(titleIndex, key, (e, k) -> e.getTitle().compareToIgnoreCase(k));
        while (i >= 0 && i < titleIndex.size() && titleIndex.get(i).getTitle().compareToIgnoreCase(key) == 0) {
            found.add(titleIndex.get(i));   // equal titles are adjacent in the sorted index
            i++;
        }
        return found;
    }

    /**
     * Autocomplete: events with a title word that starts with the prefix (ignoring case), found with the
     * prefix tree. A blank prefix gives no suggestions. {@code limit <= 0} means no limit.
     */
    public DynamicArray<Event> suggestByTitlePrefix(String prefix, int limit) {
        if (prefix == null || prefix.isBlank()) {
            return new DynamicArray<>();
        }
        return titleWords.findByPrefix(prefix, limit);
    }

    private static Comparator<Event> comparatorFor(SortField field) {
        switch (field) {
            case TITLE:
                return (a, b) -> a.getTitle().compareToIgnoreCase(b.getTitle());
            case START_DATE:
                return (a, b) -> a.getStartDateTime().compareTo(b.getStartDateTime());
            case CAPACITY:
                return (a, b) -> Integer.compare(a.getCapacity(), b.getCapacity());
            case AVAILABLE_SLOTS:
                return (a, b) -> Integer.compare(a.availableSlots(), b.availableSlots());
            case DATE_TREE:
                return (a, b) -> a.key().compareTo(b.key());
            default:
                throw new IllegalArgumentException("Unknown sort field.");
        }
    }

    private void ensureTitleIndex() {
        if (titleIndexDirty) {
            titleIndex = sortedEvents(SortField.TITLE, true);
            titleIndexDirty = false;
            titleIndexRebuilds++;
        }
    }

    private void indexTitle(Event event) {
        for (String word : PrefixTree.tokenize(event.getTitle())) {
            titleWords.insert(word, event);
        }
        titleIndexDirty = true;
    }

    private void unindexTitle(Event event) {
        for (String word : PrefixTree.tokenize(event.getTitle())) {
            titleWords.remove(word, event);
        }
        titleIndexDirty = true;
    }

    /** Snapshot of all events in insertion order. */
    public DynamicArray<Event> allEvents() {
        DynamicArray<Event> copy = new DynamicArray<>(Math.max(1, events.size()));
        for (Event e : events) {
            copy.add(e);
        }
        return copy;
    }

    /** Events in date-time order (recursive in-order traversal of the tree index). */
    public List<Event> eventsChronological() {
        return dateIndex.inOrder();
    }

    public int eventCount() { return events.size(); }

    // ---- statistics for the monitor / benchmarks ----
    public int arraySize() { return events.size(); }
    public int arrayCapacity() { return events.capacity(); }
    public int arrayResizes() { return events.resizeCount(); }
    public int hashSize() { return eventTable.size(); }
    public int hashBuckets() { return eventTable.bucketCount(); }
    public double hashLoadFactor() { return eventTable.loadFactor(); }
    public int hashRehashes() { return eventTable.rehashCount(); }
    public int hashMaxChain() { return eventTable.maxChainLength(); }
    public int treeSize() { return dateIndex.size(); }
    public int treeHeight() { return dateIndex.height(); }
    public int trieNodes() { return titleWords.nodeCount(); }
    public int trieWords() { return titleWords.wordCount(); }
    public int trieEntries() { return titleWords.entryCount(); }
    public int titleIndexRebuilds() { return titleIndexRebuilds; }

    /**
     * Verifies that the array, hash table and date index agree. Returns an empty array when
     * everything is consistent, otherwise one message per problem found.
     */
    public DynamicArray<String> checkConsistency() {
        DynamicArray<String> problems = new DynamicArray<>();
        if (events.size() != eventTable.size()) {
            problems.add("Array size " + events.size() + " differs from hash table size " + eventTable.size() + ".");
        }
        if (events.size() != dateIndex.size()) {
            problems.add("Array size " + events.size() + " differs from tree size " + dateIndex.size() + ".");
        }
        for (Event e : events) {
            if (eventTable.get(e.getEventId()) != e) {
                problems.add("Event " + e.getEventId() + " is missing from (or different in) the hash table.");
            }
            if (dateIndex.search(e.key()) != e) {
                problems.add("Event " + e.getEventId() + " is missing from (or different in) the date index.");
            }
            for (String word : PrefixTree.tokenize(e.getTitle())) {
                if (!titleWords.contains(word, e)) {
                    problems.add("Event " + e.getEventId() + " is missing the title word \"" + word + "\" in the prefix tree.");
                }
            }
        }
        int expectedEntries = 0;
        for (Event e : events) {
            expectedEntries += PrefixTree.tokenize(e.getTitle()).size();
        }
        if (expectedEntries != titleWords.entryCount()) {
            problems.add("Prefix tree holds " + titleWords.entryCount() + " word entries but the titles contain "
                    + expectedEntries + ".");
        }
        if (!titleIndexDirty) {
            if (titleIndex.size() != events.size()) {
                problems.add("Title index size " + titleIndex.size() + " differs from the catalog size.");
            }
            for (int i = 1; i < titleIndex.size(); i++) {
                if (titleIndex.get(i - 1).getTitle().compareToIgnoreCase(titleIndex.get(i).getTitle()) > 0) {
                    problems.add("Title index is not sorted at position " + i + ".");
                    break;
                }
            }
        }
        return problems;
    }
}
