package eventhub.service;

import eventhub.ds.ArrayStack;
import eventhub.ds.ChainedHashTable;
import eventhub.ds.DynamicArray;
import eventhub.ds.SinglyLinkedList;
import eventhub.model.ActionType;
import eventhub.model.Event;
import eventhub.model.EventStatus;
import eventhub.model.Reservation;
import eventhub.model.ReservationAction;
import eventhub.model.Student;
import eventhub.model.WaitingListEntry;
import eventhub.service.Result.Code;
import eventhub.util.Validators;
import java.time.LocalDateTime;
import java.util.function.Supplier;

/**
 * Reservation rules: capacity checking, duplicate prevention, cancellation, the FIFO waiting list
 * and the recent-action history. It coordinates these custom structures:
 * <ul>
 *   <li>SinglyLinkedList - reservation records (newest at the head)</li>
 *   <li>ChainedHashTable - active-reservation index keyed by "studentId|eventId" (duplicate check)</li>
 *   <li>ChainedHashTable - registered students keyed by student ID</li>
 *   <li>ArrayStack - recent reservation actions (newest first)</li>
 *   <li>LinkedQueue (inside each Event) - the waiting list</li>
 * </ul>
 * Rules that resolve open points of the design:
 * a closed event accepts no reservations and promotes nobody until it is reopened;
 * lowering the capacity below the active count keeps existing reservations, accepts no new ones
 * and returns a warning; promotion is automatic and creates the reservation immediately.
 */
public class ReservationService {
    private final EventCatalogService catalog;
    private final Supplier<LocalDateTime> clock;

    private final SinglyLinkedList<Reservation> reservations = new SinglyLinkedList<>();
    private final ChainedHashTable<String, Reservation> activeTable = new ChainedHashTable<>();
    private final ChainedHashTable<String, Student> students = new ChainedHashTable<>();
    private final ArrayStack<ReservationAction> actions = new ArrayStack<>();

    private int nextReservationNo = 1;
    private int nextEntryNo = 1;

    public ReservationService(EventCatalogService catalog) {
        this(catalog, LocalDateTime::now);
    }

    /** The clock is injectable so tests and benchmarks get deterministic timestamps. */
    public ReservationService(EventCatalogService catalog, Supplier<LocalDateTime> clock) {
        this.catalog = catalog;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ students

    /** Registers a student, or confirms an existing registration when the name matches. */
    public Result signIn(String studentId, String name) {
        Student student;
        try {
            student = new Student(studentId, name);
        } catch (IllegalArgumentException ex) {
            return Result.fail(Code.INVALID_INPUT, ex.getMessage());
        }
        Student existing = students.get(student.studentId());
        if (existing == null) {
            students.put(student.studentId(), student);
            return Result.ok(Code.CREATED, "Welcome, " + student.name() + ". You are registered.");
        }
        if (existing.name().equalsIgnoreCase(student.name())) {
            return Result.ok(Code.OK, "Welcome back, " + existing.name() + ".");
        }
        return Result.fail(Code.INVALID_INPUT,
                "Student ID " + student.studentId() + " is already registered under a different name.");
    }

    public Student findStudent(String studentId) {
        return studentId == null ? null : students.get(studentId.trim());
    }

    // ------------------------------------------------------------------ reservation

    /** Reserve a place, or join the waiting list when the event is full. */
    public Result requestReservation(String studentId, String eventId) {
        String sid;
        String eid;
        try {
            sid = Validators.requireId("Student ID", studentId);
            eid = Validators.requireId("Event ID", eventId);
        } catch (IllegalArgumentException ex) {
            return Result.fail(Code.INVALID_INPUT, ex.getMessage());
        }
        if (students.get(sid) == null) {
            return Result.fail(Code.STUDENT_NOT_FOUND,
                    "Student ID " + sid + " is not registered. Please sign in first.");
        }
        Event event = catalog.findById(eid);
        if (event == null || !event.isOpen()) {
            return Result.fail(Code.EVENT_UNAVAILABLE, "This event does not exist or is closed for reservations.");
        }
        if (hasActiveReservation(sid, eid)) {
            return Result.fail(Code.DUPLICATE_RESERVATION,
                    "You already have an active reservation for this event.");
        }
        if (event.getActiveReservationCount() < event.getCapacity()) {
            Reservation r = createReservation(event, sid, ActionType.RESERVATION_CREATED);
            return Result.ok(Code.CONFIRMED, "Reservation confirmed (" + r.getReservationId() + "). "
                    + event.availableSlots() + " slot(s) remaining.");
        }
        if (findWaitingEntry(event, sid) != null) {
            return Result.fail(Code.ALREADY_WAITLISTED, "You are already on the waiting list for this event.");
        }
        WaitingListEntry entry = new WaitingListEntry(nextEntryId(), sid, eid, clock.get());
        event.getWaitQueue().enqueue(entry);
        return Result.ok(Code.WAITLISTED, "The event is full. You are number "
                + waitingPosition(sid, eid) + " on the waiting list.");
    }

    /** Cancel an active reservation, then promote waiting students if a slot was released. */
    public Result cancelReservation(String reservationId) {
        String rid;
        try {
            rid = Validators.requireId("Reservation ID", reservationId);
        } catch (IllegalArgumentException ex) {
            return Result.fail(Code.INVALID_INPUT, ex.getMessage());
        }
        Reservation reservation = findReservationById(rid);
        if (reservation == null || !reservation.isActive()) {
            return Result.fail(Code.RESERVATION_NOT_ACTIVE, "That reservation was not found or is not active.");
        }
        reservation.cancel();
        activeTable.remove(reservation.activeKey());
        Event event = catalog.findById(reservation.getEventId());
        event.decrementActive();
        record(ActionType.RESERVATION_CANCELLED, reservation);
        int promoted = processReleasedSlot(event);
        String message = "Reservation " + rid + " cancelled.";
        if (promoted > 0) {
            message += " " + promoted + " student(s) promoted from the waiting list.";
        }
        return Result.ok(Code.CANCELLATION_SUCCESS, message, promoted);
    }

    /**
     * Gives free places to waiting students in FIFO order. Entries whose student left the list, or who
     * already hold an active reservation, are dequeued and skipped. A closed event promotes nobody.
     *
     * @return the number of students promoted
     */
    public int processReleasedSlot(Event event) {
        int promoted = 0;
        if (!event.isOpen()) {
            return 0;
        }
        while (event.getActiveReservationCount() < event.getCapacity() && !event.getWaitQueue().isEmpty()) {
            WaitingListEntry entry = event.getWaitQueue().dequeue();
            if (entry.isWaiting() && !hasActiveReservation(entry.getStudentId(), event.getEventId())) {
                createReservation(event, entry.getStudentId(), ActionType.RESERVATION_PROMOTED);
                promoted++;
            }
        }
        return promoted;
    }

    /** A student leaves a waiting list. The entry is marked cancelled and skipped later (queues cannot remove from the middle). */
    public Result leaveWaitingList(String studentId, String eventId) {
        String sid;
        String eid;
        try {
            sid = Validators.requireId("Student ID", studentId);
            eid = Validators.requireId("Event ID", eventId);
        } catch (IllegalArgumentException ex) {
            return Result.fail(Code.INVALID_INPUT, ex.getMessage());
        }
        Event event = catalog.findById(eid);
        if (event == null) {
            return Result.fail(Code.EVENT_UNAVAILABLE, "Event not found.");
        }
        WaitingListEntry entry = findWaitingEntry(event, sid);
        if (entry == null) {
            return Result.fail(Code.NOT_WAITLISTED, "You are not on the waiting list for this event.");
        }
        entry.markLeft();
        return Result.ok(Code.LEFT_WAITING_LIST, "You have left the waiting list.");
    }

    // ------------------------------------------------------------------ organizer operations

    /** Changes capacity. Raising it promotes waiting students; lowering it below the active count only warns. */
    public Result updateCapacity(String eventId, int newCapacity) {
        if (newCapacity < 1) {
            return Result.fail(Code.INVALID_INPUT, "Capacity must be a positive whole number.");
        }
        Event event = catalog.findById(eventId);
        if (event == null) {
            return Result.fail(Code.EVENT_UNAVAILABLE, "Event not found.");
        }
        event.setCapacity(newCapacity);
        if (event.getActiveReservationCount() > newCapacity) {
            return Result.ok(Code.CAPACITY_BELOW_ACTIVE_WARNING,
                    "Capacity set to " + newCapacity + ", but " + event.getActiveReservationCount()
                    + " reservations are active. They are kept; no new reservations are accepted until "
                    + "the active count falls below the capacity.");
        }
        int promoted = processReleasedSlot(event);
        String message = "Capacity updated to " + newCapacity + ".";
        if (promoted > 0) {
            message += " " + promoted + " student(s) promoted from the waiting list.";
        }
        return Result.ok(Code.UPDATED, message, promoted);
    }

    /** Opens or closes an event. Reopening promotes students who are waiting for free places. */
    public Result setEventStatus(String eventId, EventStatus status) {
        Event event = catalog.findById(eventId);
        if (event == null) {
            return Result.fail(Code.EVENT_UNAVAILABLE, "Event not found.");
        }
        if (status == null) {
            return Result.fail(Code.INVALID_INPUT, "Status is required.");
        }
        event.setStatus(status);
        int promoted = status == EventStatus.OPEN ? processReleasedSlot(event) : 0;
        String message = "Event is now " + status + ".";
        if (promoted > 0) {
            message += " " + promoted + " student(s) promoted from the waiting list.";
        }
        return Result.ok(Code.UPDATED, message, promoted);
    }

    // ------------------------------------------------------------------ queries

    public boolean hasActiveReservation(String studentId, String eventId) {
        Reservation r = activeTable.get(studentId + "|" + eventId);
        return r != null && r.isActive();
    }

    /** Linear traversal of the reservation list: O(r). */
    public Reservation findReservationById(String reservationId) {
        return reservations.findFirst(r -> r.getReservationId().equals(reservationId));
    }

    /** All records of one student, newest first. */
    public DynamicArray<Reservation> reservationsForStudent(String studentId) {
        DynamicArray<Reservation> out = new DynamicArray<>();
        for (Reservation r : reservations) {
            if (r.getStudentId().equals(studentId)) {
                out.add(r);
            }
        }
        return out;
    }

    /** All records of one event, newest first. */
    public DynamicArray<Reservation> reservationsForEvent(String eventId) {
        DynamicArray<Reservation> out = new DynamicArray<>();
        for (Reservation r : reservations) {
            if (r.getEventId().equals(eventId)) {
                out.add(r);
            }
        }
        return out;
    }

    /** Students still waiting for an event, in queue (arrival) order. */
    public DynamicArray<WaitingListEntry> waitingEntries(String eventId) {
        DynamicArray<WaitingListEntry> out = new DynamicArray<>();
        Event event = catalog.findById(eventId);
        if (event != null) {
            for (WaitingListEntry w : event.getWaitQueue()) {
                if (w.isWaiting()) {
                    out.add(w);
                }
            }
        }
        return out;
    }

    /** Every waiting-list entry (still waiting) of one student, across all events. */
    public DynamicArray<WaitingListEntry> waitingEntriesForStudent(String studentId) {
        DynamicArray<WaitingListEntry> out = new DynamicArray<>();
        for (Event event : catalog.allEvents()) {
            WaitingListEntry w = findWaitingEntry(event, studentId);
            if (w != null) {
                out.add(w);
            }
        }
        return out;
    }

    /** 1-based place in the waiting list, or 0 when the student is not waiting. */
    public int waitingPosition(String studentId, String eventId) {
        Event event = catalog.findById(eventId);
        if (event == null) {
            return 0;
        }
        int position = 0;
        for (WaitingListEntry w : event.getWaitQueue()) {
            if (w.isWaiting()) {
                position++;
                if (w.getStudentId().equals(studentId)) {
                    return position;
                }
            }
        }
        return 0;
    }

    /** The newest actions first; limit <= 0 means all. */
    public DynamicArray<ReservationAction> recentActions(int limit) {
        DynamicArray<ReservationAction> out = new DynamicArray<>();
        for (ReservationAction a : actions) {
            if (limit > 0 && out.size() >= limit) {
                break;
            }
            out.add(a);
        }
        return out;
    }

    /** The newest actions of one student first (the stack is read from the top); limit <= 0 means all. */
    public DynamicArray<ReservationAction> recentActionsForStudent(String studentId, int limit) {
        DynamicArray<ReservationAction> out = new DynamicArray<>();
        for (ReservationAction a : actions) {
            if (limit > 0 && out.size() >= limit) {
                break;
            }
            if (a.studentId().equals(studentId)) {
                out.add(a);
            }
        }
        return out;
    }

    public int reservationRecordCount() { return reservations.size(); }

    public StructureStats stats() {
        return new StructureStats(
                catalog.arraySize(), catalog.arrayCapacity(), catalog.arrayResizes(),
                catalog.hashSize(), catalog.hashBuckets(), catalog.hashLoadFactor(), catalog.hashRehashes(),
                catalog.hashMaxChain(), catalog.treeSize(), catalog.treeHeight(),
                catalog.trieNodes(), catalog.trieWords(), catalog.trieEntries(),
                reservations.size(), activeTable.size(), activeTable.bucketCount(),
                activeTable.loadFactor(), activeTable.rehashCount(), actions.size(), students.size());
    }

    // ------------------------------------------------------------------ consistency check

    /**
     * Compares the structures that hold the same facts: maintained active counts versus active records,
     * the active-key table versus the list, and waiting entries versus active reservations.
     * Returns an empty array when consistent; otherwise one message per problem.
     */
    public DynamicArray<String> checkConsistency() {
        DynamicArray<String> problems = catalog.checkConsistency();
        ChainedHashTable<String, int[]> activePerEvent = new ChainedHashTable<>();
        int totalActive = 0;
        for (Reservation r : reservations) {
            if (!r.isActive()) {
                continue;
            }
            totalActive++;
            int[] counter = activePerEvent.get(r.getEventId());
            if (counter == null) {
                counter = new int[1];
                activePerEvent.put(r.getEventId(), counter);
            }
            counter[0]++;
            if (activeTable.get(r.activeKey()) != r) {
                problems.add("Active reservation " + r.getReservationId()
                        + " is not (or not uniquely) in the active-key table.");
            }
        }
        if (totalActive != activeTable.size()) {
            problems.add("Active records (" + totalActive + ") differ from active keys (" + activeTable.size() + ").");
        }
        for (Event e : catalog.allEvents()) {
            int[] counter = activePerEvent.get(e.getEventId());
            int actual = counter == null ? 0 : counter[0];
            if (actual != e.getActiveReservationCount()) {
                problems.add("Event " + e.getEventId() + ": maintained count " + e.getActiveReservationCount()
                        + " but " + actual + " active records.");
            }
            for (WaitingListEntry w : e.getWaitQueue()) {
                if (w.isWaiting() && hasActiveReservation(w.getStudentId(), e.getEventId())) {
                    problems.add("Student " + w.getStudentId() + " is both waiting and active for " + e.getEventId() + ".");
                }
            }
        }
        return problems;
    }

    // ------------------------------------------------------------------ used when loading saved data

    public void restoreStudent(Student student) {
        students.put(student.studentId(), student);
    }

    /** Re-inserts a saved reservation. Call in oldest-first order so the newest ends up at the head. */
    public void restoreReservation(Reservation r) {
        Event event = catalog.findById(r.getEventId());
        if (event == null) {
            throw new IllegalStateException("Reservation " + r.getReservationId() + " refers to unknown event "
                    + r.getEventId() + ".");
        }
        reservations.addFirst(r);
        if (r.isActive()) {
            if (activeTable.put(r.activeKey(), r) != null) {
                throw new IllegalStateException("Duplicate active reservation for " + r.activeKey() + ".");
            }
            event.incrementActive();
        }
        nextReservationNo = Math.max(nextReservationNo, numberOf(r.getReservationId(), "R-") + 1);
    }

    public void restoreWaitingEntry(WaitingListEntry entry) {
        Event event = catalog.findById(entry.getEventId());
        if (event == null) {
            throw new IllegalStateException("Waiting entry " + entry.getEntryId() + " refers to unknown event.");
        }
        event.getWaitQueue().enqueue(entry);
        nextEntryNo = Math.max(nextEntryNo, numberOf(entry.getEntryId(), "W-") + 1);
    }

    /** Re-pushes a saved action. Call in oldest-first order so the newest ends on top. */
    public void restoreAction(ReservationAction action) {
        actions.push(action);
    }

    public DynamicArray<Student> allStudents() {
        DynamicArray<Student> out = new DynamicArray<>();
        students.forEach((id, s) -> out.add(s));
        return out;
    }

    public DynamicArray<Reservation> reservationsOldestFirst() {
        DynamicArray<Reservation> newestFirst = new DynamicArray<>();
        for (Reservation r : reservations) {
            newestFirst.add(r);
        }
        DynamicArray<Reservation> out = new DynamicArray<>(Math.max(1, newestFirst.size()));
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            out.add(newestFirst.get(i));
        }
        return out;
    }

    public DynamicArray<ReservationAction> actionsOldestFirst() {
        DynamicArray<ReservationAction> newestFirst = recentActions(0);
        DynamicArray<ReservationAction> out = new DynamicArray<>(Math.max(1, newestFirst.size()));
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            out.add(newestFirst.get(i));
        }
        return out;
    }

    // ------------------------------------------------------------------ internals

    private Reservation createReservation(Event event, String studentId, ActionType type) {
        Reservation r = new Reservation(nextReservationId(), studentId, event.getEventId(), clock.get());
        reservations.addFirst(r);
        activeTable.put(r.activeKey(), r);
        event.incrementActive();
        record(type, r);
        return r;
    }

    private void record(ActionType type, Reservation r) {
        actions.push(new ReservationAction(type, r.getReservationId(), r.getEventId(), r.getStudentId(), clock.get()));
    }

    private WaitingListEntry findWaitingEntry(Event event, String studentId) {
        return event.getWaitQueue().findFirst(w -> w.isWaiting() && w.getStudentId().equals(studentId));
    }

    private String nextReservationId() { return String.format("R-%06d", nextReservationNo++); }

    private String nextEntryId() { return String.format("W-%06d", nextEntryNo++); }

    private static int numberOf(String id, String prefix) {
        if (id.startsWith(prefix)) {
            try {
                return Integer.parseInt(id.substring(prefix.length()));
            } catch (NumberFormatException ignored) {
                // ids not made by this program do not affect the counters
            }
        }
        return 0;
    }
}
