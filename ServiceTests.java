package eventhub.test;

import eventhub.ds.DynamicArray;
import eventhub.model.*;
import eventhub.service.*;
import eventhub.service.Result.Code;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * System-level tests of the two services (EventCatalogService, ReservationService) and the sample data.
 * They exercise the manuscript's planned test cases at service level; GUI-level parts of TC-12
 * are tested in the GUI step.
 */
public final class ServiceTests {
    private ServiceTests() { }

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 20, 9, 0);

    /** A fresh catalog + reservation service with a deterministic clock. */
    private static final class Fx {
        final EventCatalogService cat = new EventCatalogService();
        final ReservationService rs;
        final int[] tick = {0};

        Fx() {
            rs = new ReservationService(cat, () -> T0.plusMinutes(tick[0]++));
        }

        Fx event(String id, int capacity) {
            Result r = cat.addEvent(id, "Event " + id, "Description of " + id, T0.plusDays(cat.eventCount() + 1), capacity);
            Check.isTrue(r.isSuccess(), "setup event " + id + ": " + r.message());
            return this;
        }

        Fx students(int n) {
            for (int i = 1; i <= n; i++) {
                Check.isTrue(rs.signIn("S" + i, "Student " + i).isSuccess(), "setup student " + i);
            }
            return this;
        }

        Result reserve(int student, String event) { return rs.requestReservation("S" + student, event); }

        /** The active reservation id of a student for an event (from the records). */
        String reservationIdOf(int student, String event) {
            for (Reservation r : rs.reservationsForStudent("S" + student)) {
                if (r.getEventId().equals(event) && r.isActive()) return r.getReservationId();
            }
            throw new AssertionError("no active reservation for S" + student + " in " + event);
        }

        void consistent() {
            DynamicArray<String> p = rs.checkConsistency();
            StringBuilder sb = new StringBuilder();
            for (String s : p) sb.append(s).append(' ');
            Check.equal(0, p.size(), "consistency problems: " + sb);
        }
    }

    private static String actionTypes(DynamicArray<ReservationAction> list) {
        List<String> names = new ArrayList<>();
        for (ReservationAction a : list) names.add(a.type().name().replace("RESERVATION_", ""));
        return names.toString();
    }

    public static void register(TestRunner t) {
        reservationTests(t);
        waitingListTests(t);
        capacityTests(t);
        catalogTests(t);
        otherTests(t);
    }

    // ---------------------------------------------------------------- reservations
    private static void reservationTests(TestRunner t) {
        t.test("SV-01", "Reservation", "TC-01", "Student S1 reserves an open event (capacity 3) with no earlier reservation",
                "CONFIRMED; one active reservation; slots 3 -> 2; structures consistent", () -> {
            Fx f = new Fx().event("E1", 3).students(1);
            Result r = f.reserve(1, "E1");
            Check.equal(Code.CONFIRMED, r.code(), "code");
            Event e = f.cat.findById("E1");
            Check.equal(1, e.getActiveReservationCount(), "active");
            Check.equal(2, e.availableSlots(), "slots");
            Check.equal(1, f.rs.reservationRecordCount(), "records");
            Check.isTrue(f.rs.hasActiveReservation("S1", "E1"), "active key");
            f.consistent();
            return "code=" + r.code() + ", active=1, slots=2, records=1; message: " + r.message();
        });
        t.test("SV-02", "Reservation", "TC-02", "Blank student ID, blank event ID, bad characters, unregistered student, unknown event",
                "Each rejected with a clear code; no record created", () -> {
            Fx f = new Fx().event("E1", 3).students(1);
            Check.equal(Code.INVALID_INPUT, f.rs.requestReservation("", "E1").code(), "blank student");
            Check.equal(Code.INVALID_INPUT, f.rs.requestReservation("S1", "  ").code(), "blank event");
            Check.equal(Code.INVALID_INPUT, f.rs.requestReservation("S1", "E|1").code(), "pipe in id");
            Check.equal(Code.INVALID_INPUT, f.rs.requestReservation(null, "E1").code(), "null student");
            Check.equal(Code.STUDENT_NOT_FOUND, f.rs.requestReservation("S99", "E1").code(), "unregistered");
            Check.equal(Code.EVENT_UNAVAILABLE, f.rs.requestReservation("S1", "NOPE").code(), "unknown event");
            Check.equal(0, f.rs.reservationRecordCount(), "records");
            Check.equal(0, f.cat.findById("E1").getActiveReservationCount(), "active");
            return "6 invalid requests rejected (4 INVALID_INPUT, 1 STUDENT_NOT_FOUND, 1 EVENT_UNAVAILABLE); records=0";
        });
        t.test("SV-03", "Reservation", "TC-03", "S1 reserves the same event twice",
                "Second request DUPLICATE_RESERVATION; active count stays 1", () -> {
            Fx f = new Fx().event("E1", 3).students(1);
            f.reserve(1, "E1");
            Result r = f.reserve(1, "E1");
            Check.equal(Code.DUPLICATE_RESERVATION, r.code(), "code");
            Check.equal(1, f.cat.findById("E1").getActiveReservationCount(), "active");
            Check.equal(1, f.rs.reservationRecordCount(), "records");
            f.consistent();
            return "second request code=" + r.code() + ", active=1, records=1";
        });
        t.test("SV-04", "Reservation", "TC-08", "Reserve an event after the organizer closed it",
                "EVENT_UNAVAILABLE; capacity and records unchanged", () -> {
            Fx f = new Fx().event("E1", 3).students(1);
            f.rs.setEventStatus("E1", EventStatus.CLOSED);
            Result r = f.reserve(1, "E1");
            Check.equal(Code.EVENT_UNAVAILABLE, r.code(), "code");
            Check.equal(0, f.rs.reservationRecordCount(), "records");
            Check.equal(0, f.cat.findById("E1").getActiveReservationCount(), "active");
            return "code=" + r.code() + ", records=0, active=0";
        });
        t.test("SV-05", "Reservation", "TC-09", "Capacity 5: five students reserve, a sixth asks",
                "Active count reaches exactly 5; the sixth is not confirmed (waitlisted)", () -> {
            Fx f = new Fx().event("E1", 5).students(6);
            for (int i = 1; i <= 5; i++) Check.equal(Code.CONFIRMED, f.reserve(i, "E1").code(), "student " + i);
            Event e = f.cat.findById("E1");
            Check.equal(5, e.getActiveReservationCount(), "active at capacity");
            Check.equal(0, e.availableSlots(), "slots");
            Result r = f.reserve(6, "E1");
            Check.equal(Code.WAITLISTED, r.code(), "sixth");
            Check.equal(5, e.getActiveReservationCount(), "still 5");
            f.consistent();
            return "active=5 at capacity 5; sixth request code=" + r.code() + "; active still 5";
        });
        t.test("SV-06", "Reservation", "TC-17", "Reserve, cancel, reserve the same event again",
                "Active key removed on cancel; second reservation CONFIRMED with a new ID; two records (one cancelled)", () -> {
            Fx f = new Fx().event("E1", 2).students(1);
            f.reserve(1, "E1");
            String first = f.reservationIdOf(1, "E1");
            Check.equal(Code.CANCELLATION_SUCCESS, f.rs.cancelReservation(first).code(), "cancel");
            Check.isTrue(!f.rs.hasActiveReservation("S1", "E1"), "key removed");
            Result r = f.reserve(1, "E1");
            Check.equal(Code.CONFIRMED, r.code(), "re-reserve");
            String second = f.reservationIdOf(1, "E1");
            Check.isTrue(!first.equals(second), "new id");
            Check.equal(2, f.rs.reservationRecordCount(), "records");
            Check.equal(1, f.cat.findById("E1").getActiveReservationCount(), "active");
            f.consistent();
            return "first=" + first + " cancelled, second=" + second + " confirmed; records=2, active=1";
        });
        t.test("SV-07", "Reservation", "TC-05", "Cancel an active reservation when nobody is waiting",
                "CANCELLATION_SUCCESS; slot becomes available; nobody promoted", () -> {
            Fx f = new Fx().event("E1", 2).students(1);
            f.reserve(1, "E1");
            Result r = f.rs.cancelReservation(f.reservationIdOf(1, "E1"));
            Check.equal(Code.CANCELLATION_SUCCESS, r.code(), "code");
            Check.equal(0, r.promoted(), "promoted");
            Check.equal(2, f.cat.findById("E1").availableSlots(), "slots");
            f.consistent();
            return "code=" + r.code() + ", promoted=0, slots=2";
        });
        t.test("SV-08", "Reservation", "TC-02", "Cancel with a blank ID, an unknown ID, and an already-cancelled reservation",
                "INVALID_INPUT, RESERVATION_NOT_ACTIVE, RESERVATION_NOT_ACTIVE; no changes", () -> {
            Fx f = new Fx().event("E1", 2).students(1);
            f.reserve(1, "E1");
            String id = f.reservationIdOf(1, "E1");
            f.rs.cancelReservation(id);
            int actions = f.rs.recentActions(0).size();
            Check.equal(Code.INVALID_INPUT, f.rs.cancelReservation("").code(), "blank");
            Check.equal(Code.RESERVATION_NOT_ACTIVE, f.rs.cancelReservation("R-999999").code(), "unknown");
            Check.equal(Code.RESERVATION_NOT_ACTIVE, f.rs.cancelReservation(id).code(), "again");
            Check.equal(actions, f.rs.recentActions(0).size(), "no extra actions");
            Check.equal(0, f.cat.findById("E1").getActiveReservationCount(), "active");
            f.consistent();
            return "blank -> INVALID_INPUT; unknown and already-cancelled -> RESERVATION_NOT_ACTIVE; nothing changed";
        });
        t.test("SV-09", "Reservation", "TC-12", "30 mixed reserve/cancel/waitlist/leave operations across 3 events and 10 students",
                "After every operation the maintained counts, active keys, records and queues agree", () -> {
            Fx f = new Fx().event("A", 2).event("B", 3).event("C", 1).students(10);
            java.util.Random rnd = new java.util.Random(7);
            String[] evs = {"A", "B", "C"};
            int ops = 0;
            for (int i = 0; i < 30; i++) {
                int s = 1 + rnd.nextInt(10);
                String ev = evs[rnd.nextInt(3)];
                int kind = rnd.nextInt(3);
                if (kind == 0) {
                    f.reserve(s, ev);
                } else if (kind == 1) {
                    for (Reservation r : f.rs.reservationsForStudent("S" + s)) {
                        if (r.isActive()) { f.rs.cancelReservation(r.getReservationId()); break; }
                    }
                } else {
                    f.rs.leaveWaitingList("S" + s, ev);
                }
                ops++;
                f.consistent();
            }
            return ops + " operations (seeded random, seed 7); consistency check passed after each; records="
                    + f.rs.reservationRecordCount();
        });
        t.test("SV-10", "Reservation", "TC-14", "500 students each reserve a large event (active-key hash table grows from 16 buckets)",
                "500 active keys; table rehashed; every duplicate attempt rejected; consistent", () -> {
            Fx f = new Fx().event("BIG", 1000);
            for (int i = 1; i <= 500; i++) {
                Check.isTrue(f.rs.signIn("U" + i, "User " + i).isSuccess(), "signIn " + i);
                Check.equal(Code.CONFIRMED, f.rs.requestReservation("U" + i, "BIG").code(), "reserve " + i);
            }
            StructureStats st = f.rs.stats();
            Check.equal(500, st.activeKeys(), "active keys");
            Check.isTrue(st.activeHashRehashes() > 0, "rehashed");
            for (int i = 1; i <= 500; i += 50) {
                Check.equal(Code.DUPLICATE_RESERVATION, f.rs.requestReservation("U" + i, "BIG").code(), "dup " + i);
            }
            f.consistent();
            return "activeKeys=" + st.activeKeys() + ", buckets=" + st.activeHashBuckets() + ", rehashes="
                    + st.activeHashRehashes() + ", load factor=" + String.format("%.3f", st.activeHashLoadFactor());
        });
    }

    // ---------------------------------------------------------------- waiting list
    private static void waitingListTests(TestRunner t) {
        t.test("SV-11", "Waiting list", "TC-04", "Capacity 1: S1 reserves, S2 asks (full), S2 asks again",
                "S2 WAITLISTED at position 1; repeat is ALREADY_WAITLISTED; active stays 1", () -> {
            Fx f = new Fx().event("E1", 1).students(2);
            f.reserve(1, "E1");
            Result r = f.reserve(2, "E1");
            Check.equal(Code.WAITLISTED, r.code(), "code");
            Check.equal(1, f.rs.waitingPosition("S2", "E1"), "position");
            Check.equal(Code.ALREADY_WAITLISTED, f.reserve(2, "E1").code(), "repeat");
            Check.equal(1, f.cat.findById("E1").getActiveReservationCount(), "active");
            Check.equal(1, f.rs.waitingEntries("E1").size(), "queue size");
            f.consistent();
            return "S2 code=" + r.code() + " position 1; repeat -> ALREADY_WAITLISTED; active=1, waiting entries=1";
        });
        t.test("SV-12", "Waiting list", "TC-06", "Capacity 1: S1 holds; S2, S3, S4 wait; S1 cancels, then the promoted student cancels",
                "S2 promoted first, then S3 (FIFO); positions shift correctly", () -> {
            Fx f = new Fx().event("E1", 1).students(4);
            f.reserve(1, "E1");
            f.reserve(2, "E1"); f.reserve(3, "E1"); f.reserve(4, "E1");
            Result r1 = f.rs.cancelReservation(f.reservationIdOf(1, "E1"));
            Check.equal(1, r1.promoted(), "promoted 1");
            Check.isTrue(f.rs.hasActiveReservation("S2", "E1"), "S2 active");
            Check.equal(1, f.rs.waitingPosition("S3", "E1"), "S3 position");
            Check.equal(2, f.rs.waitingPosition("S4", "E1"), "S4 position");
            Result r2 = f.rs.cancelReservation(f.reservationIdOf(2, "E1"));
            Check.equal(1, r2.promoted(), "promoted 2");
            Check.isTrue(f.rs.hasActiveReservation("S3", "E1"), "S3 active");
            Check.isTrue(!f.rs.hasActiveReservation("S4", "E1"), "S4 still waiting");
            Check.equal(1, f.rs.waitingPosition("S4", "E1"), "S4 now first");
            Check.equal(1, f.cat.findById("E1").getActiveReservationCount(), "active");
            f.consistent();
            return "first cancel promoted S2; second promoted S3; S4 now at position 1; active=1";
        });
        t.test("SV-13", "Waiting list", "TC-21", "S2 and S3 wait; S2 leaves; the active student cancels",
                "S2's entry is not promoted; S3 is promoted", () -> {
            Fx f = new Fx().event("E1", 1).students(3);
            f.reserve(1, "E1"); f.reserve(2, "E1"); f.reserve(3, "E1");
            Result leave = f.rs.leaveWaitingList("S2", "E1");
            Check.equal(Code.LEFT_WAITING_LIST, leave.code(), "leave");
            Check.equal(1, f.rs.waitingPosition("S3", "E1"), "S3 moved up");
            Check.equal(Code.NOT_WAITLISTED, f.rs.leaveWaitingList("S2", "E1").code(), "leave twice");
            f.rs.cancelReservation(f.reservationIdOf(1, "E1"));
            Check.isTrue(!f.rs.hasActiveReservation("S2", "E1"), "S2 not promoted");
            Check.isTrue(f.rs.hasActiveReservation("S3", "E1"), "S3 promoted");
            f.consistent();
            return "S2 left (second leave -> NOT_WAITLISTED); on cancellation S3 was promoted and S2 was skipped";
        });
        t.test("SV-14", "Waiting list", "TC-11", "Empty waiting queue: release a slot, process directly, leave without being queued",
                "No failure, nothing promoted, NOT_WAITLISTED", () -> {
            Fx f = new Fx().event("E1", 1).students(1);
            f.reserve(1, "E1");
            Result r = f.rs.cancelReservation(f.reservationIdOf(1, "E1"));
            Check.equal(0, r.promoted(), "promoted");
            Check.equal(0, f.rs.processReleasedSlot(f.cat.findById("E1")), "process on empty queue");
            Check.equal(Code.NOT_WAITLISTED, f.rs.leaveWaitingList("S1", "E1").code(), "leave");
            Check.equal(Code.EVENT_UNAVAILABLE, f.rs.leaveWaitingList("S1", "NOPE").code(), "unknown event");
            f.consistent();
            return "cancel promoted 0; processReleasedSlot on empty queue returned 0; leave -> NOT_WAITLISTED";
        });
        t.test("SV-15", "Waiting list", "TC-06", "Event closed while students wait; a slot is released; the event is reopened",
                "No promotion while closed; reopening promotes the first waiting student", () -> {
            Fx f = new Fx().event("E1", 1).students(2);
            f.reserve(1, "E1"); f.reserve(2, "E1");
            f.rs.setEventStatus("E1", EventStatus.CLOSED);
            Result c = f.rs.cancelReservation(f.reservationIdOf(1, "E1"));
            Check.equal(0, c.promoted(), "no promotion while closed");
            Check.isTrue(!f.rs.hasActiveReservation("S2", "E1"), "S2 still waiting");
            Result o = f.rs.setEventStatus("E1", EventStatus.OPEN);
            Check.equal(1, o.promoted(), "promotion on reopen");
            Check.isTrue(f.rs.hasActiveReservation("S2", "E1"), "S2 active");
            f.consistent();
            return "closed: cancel promoted 0; reopen promoted 1 (S2 now active)";
        });
    }

    // ---------------------------------------------------------------- capacity
    private static void capacityTests(TestRunner t) {
        t.test("SV-16", "Capacity", "TC-22", "Capacity 3 with 3 active and S4 waiting; organizer lowers capacity to 2; then two cancellations",
                "CAPACITY_BELOW_ACTIVE_WARNING; reservations kept; slots never negative; S4 promoted only when active < capacity", () -> {
            Fx f = new Fx().event("E1", 3).students(5);
            f.reserve(1, "E1"); f.reserve(2, "E1"); f.reserve(3, "E1"); f.reserve(4, "E1");
            Result r = f.rs.updateCapacity("E1", 2);
            Check.equal(Code.CAPACITY_BELOW_ACTIVE_WARNING, r.code(), "warning");
            Event e = f.cat.findById("E1");
            Check.equal(3, e.getActiveReservationCount(), "reservations kept");
            Check.equal(0, e.availableSlots(), "slots not negative");
            Check.equal(Code.WAITLISTED, f.reserve(5, "E1").code(), "new request waits");
            Check.equal(0, f.rs.cancelReservation(f.reservationIdOf(1, "E1")).promoted(), "active 2 = capacity: none promoted");
            Check.equal(1, f.rs.cancelReservation(f.reservationIdOf(2, "E1")).promoted(), "active 1 < capacity: one promoted");
            Check.isTrue(f.rs.hasActiveReservation("S4", "E1"), "S4 active");
            f.consistent();
            return "warning returned; active stayed 3, slots=0; promotion only after active fell below 2 (S4 promoted second cancel)";
        });
        t.test("SV-17", "Capacity", "TC-22", "Raise capacity from 1 to 3 with two students waiting; capacity 0 and unknown event",
                "UPDATED with 2 promoted; capacity 0 -> INVALID_INPUT; unknown -> EVENT_UNAVAILABLE", () -> {
            Fx f = new Fx().event("E1", 1).students(3);
            f.reserve(1, "E1"); f.reserve(2, "E1"); f.reserve(3, "E1");
            Result r = f.rs.updateCapacity("E1", 3);
            Check.equal(Code.UPDATED, r.code(), "code");
            Check.equal(2, r.promoted(), "promoted");
            Check.equal(3, f.cat.findById("E1").getActiveReservationCount(), "active");
            Check.equal(Code.INVALID_INPUT, f.rs.updateCapacity("E1", 0).code(), "zero");
            Check.equal(Code.INVALID_INPUT, f.rs.updateCapacity("E1", -4).code(), "negative");
            Check.equal(Code.EVENT_UNAVAILABLE, f.rs.updateCapacity("NOPE", 5).code(), "unknown");
            Check.equal(3, f.cat.findById("E1").getCapacity(), "capacity unchanged by invalid requests");
            f.consistent();
            return "capacity 1 -> 3 promoted " + r.promoted() + "; invalid capacities and unknown event rejected";
        });
    }

    // ---------------------------------------------------------------- catalog
    private static void catalogTests(TestRunner t) {
        t.test("SV-18", "Catalog", "TC-10", "Add 25 events (array starts at capacity 4)",
                "Array grows 4->8->16->32 (3 resizes); all events found by hash lookup; tree and hash sizes match", () -> {
            EventCatalogService c = new EventCatalogService();
            for (int i = 1; i <= 25; i++) {
                Check.isTrue(c.addEvent(String.format("E%02d", i), "Event " + i, "", T0.plusDays(i), 10).isSuccess(), "add " + i);
            }
            Check.equal(25, c.arraySize(), "array size");
            Check.equal(32, c.arrayCapacity(), "array capacity");
            Check.equal(3, c.arrayResizes(), "resizes");
            for (int i = 1; i <= 25; i++) Check.isTrue(c.findById(String.format("E%02d", i)) != null, "find " + i);
            Check.equal(25, c.hashSize(), "hash size");
            Check.equal(25, c.treeSize(), "tree size");
            Check.equal(0, c.checkConsistency().size(), "consistency");
            return "size=25, capacity=" + c.arrayCapacity() + ", resizes=" + c.arrayResizes()
                    + ", hash buckets=" + c.hashBuckets() + ", tree height=" + c.treeHeight();
        });
        t.test("SV-19", "Catalog", "TC-13", "Add events in mixed order, two with the identical start time",
                "Chronological list is date ordered; identical times ordered by event ID", () -> {
            EventCatalogService c = new EventCatalogService();
            c.addEvent("D", "Fourth", "", T0.plusDays(4), 5);
            c.addEvent("B", "Second b", "", T0.plusDays(2), 5);
            c.addEvent("A", "Second a", "", T0.plusDays(2), 5);
            c.addEvent("C", "Third", "", T0.plusDays(3), 5);
            c.addEvent("Z", "First", "", T0.plusDays(1), 5);
            List<String> order = new ArrayList<>();
            for (Event e : c.eventsChronological()) order.add(e.getEventId());
            Check.equal("[Z, A, B, C, D]", order.toString(), "order");
            return "chronological order=" + order + " (A before B at the same time)";
        });
        t.test("SV-20", "Catalog", "TC-07", "Search for a missing ID and a missing title, then use the catalog",
                "Empty results, no failure, catalog still usable; present items found; blank term lists all", () -> {
            Fx f = new Fx().event("E1", 2).event("E2", 2);
            Check.equal(0, f.cat.search("NOPE").size(), "missing id");
            Check.equal(0, f.cat.search("zzzz").size(), "missing title");
            Check.equal(null, f.cat.findById("NOPE"), "findById missing");
            Check.equal(null, f.cat.findById(null), "findById null");
            Check.equal(1, f.cat.search("e1").size(), "id match ignoring case");
            Check.equal(2, f.cat.search("event").size(), "title contains");
            Check.equal(2, f.cat.search("  ").size(), "blank lists all");
            Check.isTrue(f.cat.addEvent("E3", "Still works", "", T0, 3).isSuccess(), "add after misses");
            return "missing searches returned 0 results; 'e1' -> 1; 'event' -> 2; blank -> all; add still works";
        });
        t.test("SV-21", "Catalog", "TC-02", "Duplicate event ID; capacity 0; blank title; missing date",
                "DUPLICATE_EVENT / INVALID_INPUT; catalog unchanged", () -> {
            Fx f = new Fx().event("E1", 2);
            Check.equal(Code.DUPLICATE_EVENT, f.cat.addEvent("E1", "Again", "", T0, 3).code(), "duplicate");
            Check.equal(Code.INVALID_INPUT, f.cat.addEvent("E2", "T", "", T0, 0).code(), "capacity 0");
            Check.equal(Code.INVALID_INPUT, f.cat.addEvent("E2", " ", "", T0, 3).code(), "blank title");
            Check.equal(Code.INVALID_INPUT, f.cat.addEvent("E2", "T", "", null, 3).code(), "no date");
            Check.equal(1, f.cat.eventCount(), "count");
            Check.equal(0, f.cat.checkConsistency().size(), "consistency");
            return "4 invalid additions rejected; catalog still has 1 event";
        });
        t.test("SV-22", "Catalog", "TC-13", "Change an event's start date and title",
                "Date index moves the event; chronological order and title search follow", () -> {
            EventCatalogService c = new EventCatalogService();
            c.addEvent("A", "Alpha", "", T0.plusDays(1), 5);
            c.addEvent("B", "Beta", "", T0.plusDays(2), 5);
            c.addEvent("C", "Gamma", "", T0.plusDays(3), 5);
            Result r = c.updateEventDetails("A", "Alpha Renamed", "new", T0.plusDays(10));
            Check.equal(Code.UPDATED, r.code(), "code");
            List<String> order = new ArrayList<>();
            for (Event e : c.eventsChronological()) order.add(e.getEventId());
            Check.equal("[B, C, A]", order.toString(), "order");
            Check.equal(1, c.search("renamed").size(), "search new title");
            Check.equal(Code.INVALID_INPUT, c.updateEventDetails("A", "", "", T0).code(), "blank title");
            Check.equal(Code.EVENT_UNAVAILABLE, c.updateEventDetails("NOPE", "x", "", T0).code(), "unknown");
            Check.equal(0, c.checkConsistency().size(), "consistency");
            return "after moving A to +10 days the order is " + order + "; invalid updates rejected";
        });
        t.test("SV-23", "Catalog", "TC-19", "Remove an unused middle event; try to remove events that are in use or unknown",
                "Removed from array, hash table and tree; in-use event refused; others unaffected", () -> {
            Fx f = new Fx().event("E1", 1).event("E2", 1).event("E3", 1).students(2);
            f.reserve(1, "E3");
            f.reserve(2, "E3");  // S2 waits
            Check.equal(Code.REMOVED, f.cat.removeEvent("E2").code(), "remove unused");
            Check.equal(null, f.cat.findById("E2"), "gone from hash");
            Check.equal(2, f.cat.treeSize(), "tree size");
            Check.equal(Code.EVENT_IN_USE, f.cat.removeEvent("E3").code(), "in use");
            Check.equal(Code.EVENT_UNAVAILABLE, f.cat.removeEvent("NOPE").code(), "unknown");
            List<String> arr = new ArrayList<>();
            for (Event e : f.cat.allEvents()) arr.add(e.getEventId());
            Check.equal("[E1, E3]", arr.toString(), "array order");
            f.consistent();
            return "E2 removed; array=" + arr + "; E3 (active + waiting) refused with EVENT_IN_USE";
        });
    }

    // ---------------------------------------------------------------- other
    private static void otherTests(TestRunner t) {
        t.test("SV-24", "Actions stack", "TC-12", "Create, create, cancel, then a promotion; read the recent actions",
                "Newest first: PROMOTED, CANCELLED, CREATED, CREATED; limit returns only the newest", () -> {
            Fx f = new Fx().event("E1", 2).students(3);
            f.reserve(1, "E1"); f.reserve(2, "E1"); f.reserve(3, "E1");  // S3 waits
            f.rs.cancelReservation(f.reservationIdOf(1, "E1"));          // CANCELLED then PROMOTED (S3)
            String all = actionTypes(f.rs.recentActions(0));
            Check.equal("[PROMOTED, CANCELLED, CREATED, CREATED]", all, "all");
            Check.equal("[PROMOTED, CANCELLED]", actionTypes(f.rs.recentActions(2)), "limit 2");
            Check.equal(0, new Fx().rs.recentActions(5).size(), "empty history");
            return "recent actions newest first = " + all + "; limit 2 returns the two newest; empty history returns none";
        });
        t.test("SV-36", "Actions stack", "TC-12", "S1 and S2 make reservations; read each student's recent actions, with and without a limit",
                "Only that student's actions, newest first; limit respected; unknown student gets none", () -> {
            Fx f = new Fx().event("E1", 5).event("E2", 5).students(2);
            f.reserve(1, "E1"); f.reserve(2, "E1"); f.reserve(1, "E2");
            f.rs.cancelReservation(f.reservationIdOf(2, "E1"));
            Check.equal("[CREATED, CREATED]", actionTypes(f.rs.recentActionsForStudent("S1", 0)), "S1");
            Check.equal("E2", f.rs.recentActionsForStudent("S1", 0).get(0).eventId(), "newest first");
            Check.equal("[CANCELLED, CREATED]", actionTypes(f.rs.recentActionsForStudent("S2", 0)), "S2");
            Check.equal(1, f.rs.recentActionsForStudent("S1", 1).size(), "limit");
            Check.equal(0, f.rs.recentActionsForStudent("NOBODY", 0).size(), "unknown");
            return "S1: [CREATED, CREATED] newest first; S2: [CANCELLED, CREATED]; limit 1 -> 1 action; unknown student -> none";
        });
        t.test("SV-25", "Students", "TC-02", "Sign in: new, same ID and name, same ID different name, invalid",
                "CREATED, OK, INVALID_INPUT, INVALID_INPUT", () -> {
            Fx f = new Fx();
            Check.equal(Code.CREATED, f.rs.signIn("S1", "Ana Reyes").code(), "new");
            Check.equal(Code.OK, f.rs.signIn("S1", "ana reyes").code(), "same");
            Check.equal(Code.INVALID_INPUT, f.rs.signIn("S1", "Someone Else").code(), "different name");
            Check.equal(Code.INVALID_INPUT, f.rs.signIn("", "X").code(), "blank id");
            Check.equal(Code.INVALID_INPUT, f.rs.signIn("S2", " ").code(), "blank name");
            Check.equal(1, f.rs.stats().studentCount(), "student count");
            return "new -> CREATED; same name (any case) -> OK; different name, blank ID, blank name -> INVALID_INPUT";
        });
        t.test("SV-26", "Result flags", "-", "Which result codes count as success / change data",
                "Failures and plain OK do not change data; confirmations and warnings do", () -> {
            Check.isTrue(Result.ok(Code.CONFIRMED, "").changedData(), "confirmed");
            Check.isTrue(Result.ok(Code.CAPACITY_BELOW_ACTIVE_WARNING, "").changedData(), "warning changes capacity");
            Check.isTrue(Result.ok(Code.CAPACITY_BELOW_ACTIVE_WARNING, "").isWarning(), "isWarning");
            Check.isTrue(!Result.ok(Code.OK, "").changedData(), "OK changes nothing");
            Check.isTrue(!Result.fail(Code.DUPLICATE_RESERVATION, "").isSuccess(), "failure");
            Check.isTrue(!Result.fail(Code.INVALID_INPUT, "").changedData(), "invalid");
            return "success/changedData flags behave as designed for 6 sample codes";
        });
        t.test("SV-27", "Sample data", "-", "Populate the sample dataset and add demo reservations",
                "8 events, 10 students; EV-008 closed; same-time events ordered by ID; EV-002 full with one waiting", () -> {
            EventHubSystem s = new EventHubSystem(java.nio.file.Path.of("unused"), () -> T0, false);
            SampleData.populate(s);
            SampleData.addDemoReservations(s);
            Check.equal(SampleData.EVENT_COUNT, s.catalog().eventCount(), "events");
            Check.equal(SampleData.STUDENT_COUNT, s.reservations().stats().studentCount(), "students");
            Check.equal(EventStatus.CLOSED, s.catalog().findById("EV-008").getStatus(), "closed");
            List<String> order = new ArrayList<>();
            for (Event e : s.catalog().eventsChronological()) order.add(e.getEventId());
            Check.equal("[EV-008, EV-001, EV-002, EV-003, EV-004, EV-005, EV-006, EV-007]", order.toString(), "order");
            Check.equal(2, s.catalog().findById("EV-002").getActiveReservationCount(), "EV-002 active");
            Check.equal(1, s.reservations().waitingPosition("2026-0003", "EV-002"), "waiting");
            Check.equal(1, s.catalog().search("java").size(), "search java");
            Check.equal(0, s.reservations().checkConsistency().size(), "consistency");
            return "events=8, students=10, chronological=" + order + ", EV-002 active=2 with 2026-0003 waiting at position 1";
        });
    }
}
